package com.example.jobTracker.services;

import com.example.jobTracker.dtos.FreePlanChoiceRequest;
import com.example.jobTracker.entities.Plan;
import com.example.jobTracker.entities.UserEntity;
import com.example.jobTracker.exceptions.LimitReachedException;
import com.example.jobTracker.repositories.IDocumentRepository;
import com.example.jobTracker.repositories.IFolderRepository;
import com.example.jobTracker.repositories.IKanbanRepository;
import com.example.jobTracker.repositories.IUserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;

/**
 * Locks what doesn't fit the free plan when Premium ends, and unlocks it all
 * when Premium starts again. Nothing is deleted: locked boards, folders and
 * files stay visible and can be deleted, but not opened or changed.
 *
 * <p>When Premium ends the oldest items are kept usable. The user may then
 * choose, once, which items to keep instead ({@link #choose}) or confirm the
 * oldest ({@link #keepOldest}). Choosing again needs Premium again.
 */
@Service
@RequiredArgsConstructor
public class PlanLockService {

    public static final String NOT_ON_FREE = "You’re on Premium, so nothing is locked.";
    public static final String ALREADY_CHOSEN = "You’ve already chosen what to keep. Upgrade to Premium to change it.";
    public static final String NOT_FOUND = "Some of the chosen items weren’t found.";
    public static final String FILE_OUTSIDE_FOLDER = "Files can only be kept if their folder is kept too.";

    private final IUserRepository userRepository;
    private final IKanbanRepository kanbanRepository;
    private final IFolderRepository folderRepository;
    private final IDocumentRepository documentRepository;

    /** True when the user's locks don't match their plan yet. Cheap: no queries. */
    public static boolean needsSync(UserEntity user) {
        boolean free = user.currentPlan() == Plan.FREE;
        return free == (user.getLocksAppliedAt() == null);
    }

    /**
     * Brings the locks in line with the plan: on Premium nothing is locked, and
     * on the free plan the oldest items within its limits stay usable. Updates
     * the given user too.
     */
    @Transactional
    public void sync(UserEntity user) {
        if (!needsSync(user)) return;
        UUID userId = user.getId();
        if (user.currentPlan() == Plan.PREMIUM) {
            kanbanRepository.setLockedForUser(userId, false);
            folderRepository.setLockedForUser(userId, false);
            documentRepository.setLockedForUser(userId, false);
            saveLockState(user, null, false);
        } else {
            keepOnly(userId, oldest(userId));
            saveLockState(user, Instant.now(), false);
        }
    }

    /** Keeps the oldest items usable and uses up the one-time choice. */
    @Transactional
    public void keepOldest(UserEntity user) {
        checkCanChoose(user);
        keepOnly(user.getId(), oldest(user.getId()));
        saveLockState(user, Instant.now(), true);
    }

    /** Keeps exactly the chosen items usable and uses up the one-time choice. */
    @Transactional
    public void choose(UserEntity user, FreePlanChoiceRequest request) {
        checkCanChoose(user);
        UUID userId = user.getId();
        Plan plan = Plan.FREE;

        Set<UUID> boards = distinct(request.boardIds());
        Set<UUID> folders = distinct(request.folderIds());
        Set<UUID> documents = distinct(request.documentIds());

        if (!new HashSet<>(kanbanRepository.findIdsOldestFirst(userId)).containsAll(boards)
                || !new HashSet<>(folderRepository.findIdsOldestFirst(userId)).containsAll(folders)) {
            throw new LimitReachedException("choice", NOT_FOUND);
        }
        Map<UUID, Object[]> slots = new HashMap<>();
        for (Object[] slot : documentRepository.findSlotsOldestFirst(userId)) slots.put((UUID) slot[0], slot);
        if (!slots.keySet().containsAll(documents)) throw new LimitReachedException("choice", NOT_FOUND);

        if (boards.size() > plan.getMaxBoards()) {
            throw new LimitReachedException("choice", "Choose up to " + plan.getMaxBoards() + " boards.");
        }
        if (folders.size() > plan.getMaxFolders()) {
            throw new LimitReachedException("choice", "Choose up to " + plan.getMaxFolders() + " folders.");
        }
        if (documents.size() > plan.getMaxFiles()) {
            throw new LimitReachedException("choice", "Choose up to " + plan.getMaxFiles() + " files.");
        }
        long bytes = 0;
        for (UUID id : documents) {
            Object[] slot = slots.get(id);
            if (!folders.contains((UUID) slot[2])) throw new LimitReachedException("choice", FILE_OUTSIDE_FOLDER);
            bytes += ((Number) slot[1]).longValue();
        }
        if (bytes > plan.getMaxStorage()) {
            throw new LimitReachedException("choice",
                    "The chosen files take more than " + plan.storageLabel() + ". Choose fewer or smaller files.");
        }

        keepOnly(userId, new Kept(boards, folders, documents));
        saveLockState(user, Instant.now(), true);
    }

    private void checkCanChoose(UserEntity user) {
        if (user.currentPlan() != Plan.FREE) throw new LimitReachedException("choice", NOT_ON_FREE);
        if (user.isFreeChoiceUsed()) throw new LimitReachedException("choice", ALREADY_CHOSEN);
    }

    private record Kept(Collection<UUID> boards, Collection<UUID> folders, Collection<UUID> documents) {}

    /**
     * The oldest boards and folders within the free plan's limits, and the
     * oldest files in those folders that fit its file count and storage.
     */
    private Kept oldest(UUID userId) {
        Plan plan = Plan.FREE;
        List<UUID> boards = first(kanbanRepository.findIdsOldestFirst(userId), plan.getMaxBoards());
        List<UUID> folders = first(folderRepository.findIdsOldestFirst(userId), plan.getMaxFolders());
        Set<UUID> keptFolders = new HashSet<>(folders);

        List<UUID> documents = new ArrayList<>();
        long bytes = 0;
        for (Object[] slot : documentRepository.findSlotsOldestFirst(userId)) {
            if (documents.size() >= plan.getMaxFiles()) break;
            long size = ((Number) slot[1]).longValue();
            if (keptFolders.contains((UUID) slot[2]) && bytes + size <= plan.getMaxStorage()) {
                documents.add((UUID) slot[0]);
                bytes += size;
            }
        }
        return new Kept(boards, folders, documents);
    }

    /** Locks all of the user's items except the kept ones. */
    private void keepOnly(UUID userId, Kept kept) {
        kanbanRepository.setLockedForUser(userId, true);
        folderRepository.setLockedForUser(userId, true);
        documentRepository.setLockedForUser(userId, true);
        unlock(kept.boards(), kanbanRepository::unlock);
        unlock(kept.folders(), folderRepository::unlock);
        unlock(kept.documents(), documentRepository::unlock);
    }

    private static void unlock(Collection<UUID> ids, Consumer<Collection<UUID>> unlock) {
        if (!ids.isEmpty()) unlock.accept(ids);
    }

    private void saveLockState(UserEntity user, Instant locksAppliedAt, boolean freeChoiceUsed) {
        userRepository.setLockState(user.getId(), locksAppliedAt, freeChoiceUsed);
        user.setLocksAppliedAt(locksAppliedAt);
        user.setFreeChoiceUsed(freeChoiceUsed);
    }

    private static <T> List<T> first(List<T> list, int n) {
        return list.subList(0, Math.min(n, list.size()));
    }

    private static Set<UUID> distinct(List<UUID> ids) {
        Set<UUID> set = new LinkedHashSet<>();
        if (ids != null) for (UUID id : ids) if (id != null) set.add(id);
        return set;
    }
}
