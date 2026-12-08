package com.example.jobTracker.services;

import com.example.jobTracker.dtos.CreateKanbanRequest;
import com.example.jobTracker.dtos.UpdateKanbanRequest;
import com.example.jobTracker.entities.ColumnColor;
import com.example.jobTracker.entities.ColumnEntity;
import com.example.jobTracker.entities.KanbanEntity;
import com.example.jobTracker.entities.Plan;
import com.example.jobTracker.entities.Stage;
import com.example.jobTracker.entities.UserEntity;
import com.example.jobTracker.exceptions.LimitReachedException;
import com.example.jobTracker.exceptions.LockedException;
import com.example.jobTracker.exceptions.JobNotFoundException;
import com.example.jobTracker.exceptions.KanbanNotFoundException;
import com.example.jobTracker.entities.JobEntity;
import com.example.jobTracker.repositories.IJobRepository;
import com.example.jobTracker.repositories.IKanbanRepository;
import com.example.jobTracker.repositories.IUserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.Optional;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class KanbanService {

    /** Every new board starts with these columns, in this order. */
    public static final List<String> DEFAULT_COLUMNS = List.of("Applied", "Interviewed", "Followed up", "Offer");

    public static String boardLimitReached(Plan plan) {
        return "You can have up to " + plan.getMaxBoards() + " boards. Delete one to create another."
                + plan.upgradeHint("up to " + Plan.PREMIUM.getMaxBoards());
    }

    private final IKanbanRepository kanbanRepository;
    private final IUserRepository userRepository;
    private final IJobRepository jobRepository;

    @Transactional
    public KanbanEntity createKanban(CreateKanbanRequest request, UserEntity user) {

        Optional<UserEntity> optionalUser = Optional.of(userRepository.findByEmail(user.getEmail())
                .orElseThrow(() -> new UsernameNotFoundException("User was not found!")));

        Plan plan = optionalUser.get().currentPlan();
        if (kanbanRepository.countByUserIdAndLockedFalse(optionalUser.get().getId()) >= plan.getMaxBoards()) {
            throw new LimitReachedException("title", boardLimitReached(plan));
        }

        KanbanEntity kanban = KanbanEntity.builder()
                .kanbanTitle(request.getTitle())
                .kanbanDescription(request.getDescription())
                .user(optionalUser.get())
                .build();

        for (int i = 0; i < DEFAULT_COLUMNS.size(); i++) {
            kanban.addColumn(ColumnEntity.builder()
                    .columnName(DEFAULT_COLUMNS.get(i))
                    .stage(Stage.guess(DEFAULT_COLUMNS.get(i)))
                    .color(ColumnColor.forPosition(i))
                    .position(i)
                    .build());
        }

        // Columns are saved through the cascade on KanbanEntity.columns.
        return kanbanRepository.save(kanban);
    }

    /** One of the user's boards, with its columns and jobs loaded. */
    @Transactional(readOnly = true)
    public KanbanEntity getKanban(UUID kanbanId, UserEntity user) {
        KanbanEntity kanban = findUsableKanban(kanbanId, user);
        kanban.getColumns().forEach(column -> column.getJobs().size());
        return kanban;
    }

    @Transactional
    public KanbanEntity updateKanban(UUID kanbanId, UpdateKanbanRequest request, UserEntity user) {
        KanbanEntity kanban = findUsableKanban(kanbanId, user);
        kanban.setKanbanTitle(request.getTitle().trim());
        String description = request.getDescription();
        kanban.setKanbanDescription(description == null || description.isBlank() ? null : description.trim());
        return kanbanRepository.save(kanban);
    }

    /** Deletes the board; its columns and their jobs go with it (cascade). */
    @Transactional
    public void deleteKanban(UUID kanbanId, UserEntity user) {
        kanbanRepository.delete(findOwnedKanban(kanbanId, user));
    }

    public static final String SOME_BOARDS_NOT_FOUND = "Some of the boards weren’t found. Nothing was deleted.";

    /**
     * Deletes several boards at once, with their columns and jobs. Locked boards
     * too, like single deletes. All or nothing: if any isn't the user's, none go.
     */
    @Transactional
    public void deleteKanbans(Collection<UUID> kanbanIds, UserEntity user) {
        Set<UUID> ids = new HashSet<>(kanbanIds);
        List<KanbanEntity> kanbans = kanbanRepository.findAllByIdInAndUserId(ids, user.getId());
        if (kanbans.size() != ids.size()) throw new KanbanNotFoundException(SOME_BOARDS_NOT_FOUND);
        kanbanRepository.deleteAll(kanbans);
    }

    public static final String SOME_JOBS_NOT_FOUND = "Some of the jobs weren’t found on this board. Nothing was deleted.";

    /**
     * Deletes the chosen jobs from the board. All or nothing: if any isn't on
     * this board, none go. Returns the board with its columns renumbered.
     */
    @Transactional
    public KanbanEntity deleteJobs(UUID kanbanId, Collection<UUID> jobIds, UserEntity user) {
        KanbanEntity kanban = findUsableKanban(kanbanId, user);
        Set<UUID> ids = new HashSet<>(jobIds);
        List<JobEntity> chosen = kanban.getColumns().stream()
                .flatMap(column -> column.getJobs().stream())
                .filter(job -> ids.contains(job.getId()))
                .toList();
        if (chosen.size() != ids.size()) throw new JobNotFoundException(SOME_JOBS_NOT_FOUND);
        removeJobs(kanban, chosen);
        return kanban;
    }

    /** "Clear columns": deletes every job on the board; the columns stay. Returns the emptied board. */
    @Transactional
    public KanbanEntity clearJobs(UUID kanbanId, UserEntity user) {
        KanbanEntity kanban = findUsableKanban(kanbanId, user);
        removeJobs(kanban, kanban.getColumns().stream().flatMap(column -> column.getJobs().stream()).toList());
        return kanban;
    }

    /** Deletes the jobs and keeps each column's job order (0..n-1) and count in step. */
    private void removeJobs(KanbanEntity kanban, List<JobEntity> jobs) {
        Set<UUID> gone = new HashSet<>();
        jobs.forEach(job -> gone.add(job.getId()));
        for (ColumnEntity column : kanban.getColumns()) {
            column.getJobs().removeIf(job -> gone.contains(job.getId()));
            List<JobEntity> left = column.getJobs();
            for (int i = 0; i < left.size(); i++) left.get(i).setSortOrder(i);
            column.setCount(left.size());
        }
        jobRepository.deleteAll(jobs);
    }

    /** The user's board, if it isn't locked. Package-private for the extension's job adding. */
    KanbanEntity findUsableKanban(UUID kanbanId, UserEntity user) {
        KanbanEntity kanban = findOwnedKanban(kanbanId, user);
        if (kanban.isLocked()) throw new LockedException(LockedException.BOARD);
        return kanban;
    }

    private KanbanEntity findOwnedKanban(UUID kanbanId, UserEntity user) {
        return kanbanRepository.findByIdAndUserId(kanbanId, user.getId())
                .orElseThrow(() -> new KanbanNotFoundException(ColumnService.KANBAN_NOT_FOUND));
    }

    @Transactional(readOnly = true)
    public List<KanbanEntity> getKanbans(UserEntity user) {
        List<KanbanEntity> kanbans = kanbanRepository.findAllByUserId(user.getId());
        // Load the lazy column and job collections while the transaction is open.
        kanbans.forEach(kanban -> kanban.getColumns().forEach(column -> column.getJobs().size()));
        return kanbans;
    }
}
