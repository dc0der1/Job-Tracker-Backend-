package com.example.jobTracker.services;

import com.example.jobTracker.exceptions.LockedException;
import com.example.jobTracker.dtos.CreateJobRequest;
import com.example.jobTracker.dtos.JobDetailsRequest;
import com.example.jobTracker.dtos.MoveJobRequest;
import com.example.jobTracker.entities.ColumnEntity;
import com.example.jobTracker.entities.JobEntity;
import com.example.jobTracker.entities.Stage;
import com.example.jobTracker.entities.UserEntity;
import com.example.jobTracker.exceptions.ColumnNotFoundException;
import com.example.jobTracker.exceptions.JobNotFoundException;
import com.example.jobTracker.repositories.IColumnRepository;
import com.example.jobTracker.repositories.IJobRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Comparator;
import java.util.List;
import java.util.UUID;

/**
 * Create, edit, move and delete jobs. Like columns, every operation is scoped
 * to the authenticated user, and other users' jobs are reported as "not found".
 * Each column's job order (sortOrder 0..n-1) and its count are kept in sync here.
 */
@Service
@RequiredArgsConstructor
public class JobService {

    public static final String JOB_NOT_FOUND = "No job found with this id";

    private final IJobRepository jobRepository;
    private final IColumnRepository columnRepository;

    @Transactional
    public JobEntity createJob(CreateJobRequest request, UserEntity user) {
        return createJob(request, request.getColumnId(), user);
    }

    /** Adds a job with these details to the bottom of the user's column. */
    @Transactional
    public JobEntity createJob(JobDetailsRequest request, UUID columnId, UserEntity user) {

        ColumnEntity column = findOwnedColumn(columnId, user);

        // New jobs go to the bottom of the column.
        int nextOrder = column.getJobs().stream()
                .mapToInt(JobEntity::getSortOrder)
                .max()
                .orElse(-1) + 1;

        JobEntity job = JobEntity.builder()
                .column(column)
                .sortOrder(nextOrder)
                .build();
        applyDetails(job, request);

        // Ids are assigned up front, so save() merges and returns a managed copy;
        // that copy (not the original) is what belongs in the column's list.
        JobEntity saved = jobRepository.save(job);
        column.getJobs().add(saved);
        column.setCount(column.getJobs().size());

        return saved;
    }

    @Transactional
    public JobEntity updateJob(UUID jobId, JobDetailsRequest request, UserEntity user) {

        JobEntity job = findOwnedJob(jobId, user);
        applyDetails(job, request);

        return jobRepository.save(job);
    }

    /**
     * Moves a job to an index in a column on the same board (its own column to
     * reorder, or another one) and renumbers the affected columns.
     *
     * @return the affected columns: the target, plus the source if it differs
     */
    @Transactional
    public List<ColumnEntity> moveJob(UUID jobId, MoveJobRequest request, UserEntity user) {

        JobEntity job = findOwnedJob(jobId, user);
        ColumnEntity source = job.getColumn();
        ColumnEntity target = source.getId().equals(request.getColumnId())
                ? source
                : findOwnedColumn(request.getColumnId(), user);

        // Jobs only move between columns of the same board.
        if (!target.getKanban().getId().equals(source.getKanban().getId())) {
            throw new ColumnNotFoundException(ColumnService.COLUMN_NOT_FOUND);
        }

        // Remember how far the job got in the column it leaves, e.g. an
        // interview, even if it now moves on to a "Rejected" column.
        if (target != source) {
            job.setFurthestStage(Stage.furthest(job.getFurthestStage(), source.effectiveStage().progress()));
        }

        source.getJobs().removeIf(j -> j.getId().equals(job.getId()));
        renumber(source);

        List<JobEntity> targetJobs = target.getJobs();
        targetJobs.sort(Comparator.comparingInt(JobEntity::getSortOrder));
        targetJobs.add(Math.min(request.getIndex(), targetJobs.size()), job);
        job.setColumn(target);
        renumber(target);

        return source == target ? List.of(target) : List.of(source, target);
    }

    @Transactional
    public void deleteJob(UUID jobId, UserEntity user) {

        JobEntity job = findOwnedJob(jobId, user);
        ColumnEntity column = job.getColumn();

        column.getJobs().removeIf(j -> j.getId().equals(job.getId()));
        jobRepository.delete(job);
        renumber(column);
    }

    /** Gives the column's jobs sortOrder 0..n-1 in list order and updates its count. */
    private void renumber(ColumnEntity column) {
        List<JobEntity> jobs = column.getJobs();
        for (int i = 0; i < jobs.size(); i++) {
            jobs.get(i).setSortOrder(i);
        }
        column.setCount(jobs.size());
    }

    private void applyDetails(JobEntity job, JobDetailsRequest request) {
        job.setCompany(request.getCompany().trim());
        job.setPosition(request.getPosition().trim());
        job.setAppliedDate(request.getAppliedDate());
        job.setDescription(clean(request.getDescription()));
        job.setContactName(clean(request.getContactName()));
        job.setContactRole(clean(request.getContactRole()));
        job.setContactType(request.getContactType());
        job.setLocation(clean(request.getLocation()));
        job.setWorkMode(request.getWorkMode());
        job.setFollowUpDate(request.getFollowUpDate());
        job.setDeadline(request.getDeadline());
        job.setSource(clean(request.getSource()));
    }

    /** Trims optional text and stores blank values as null. */
    private static String clean(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    private JobEntity findOwnedJob(UUID jobId, UserEntity user) {
        JobEntity job = jobRepository.findByIdAndColumnKanbanUserId(jobId, user.getId())
                .orElseThrow(() -> new JobNotFoundException(JOB_NOT_FOUND));
        if (job.getColumn().getKanban().isLocked()) throw new LockedException(LockedException.BOARD);
        return job;
    }

    private ColumnEntity findOwnedColumn(UUID columnId, UserEntity user) {
        ColumnEntity column = columnRepository.findByIdAndKanbanUserId(columnId, user.getId())
                .orElseThrow(() -> new ColumnNotFoundException(ColumnService.COLUMN_NOT_FOUND));
        if (column.getKanban().isLocked()) throw new LockedException(LockedException.BOARD);
        return column;
    }
}
