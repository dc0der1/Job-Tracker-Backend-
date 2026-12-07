package com.example.jobTracker.repositories;

import com.example.jobTracker.entities.JobEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface IJobRepository extends JpaRepository<JobEntity, UUID> {

    /** The user's jobs applied for in [from, to], oldest first, with their board loaded. */
    @Query("select j from jobs j join fetch j.column c join fetch c.kanban k "
            + "where k.user.id = :userId and j.appliedDate between :from and :to "
            + "order by j.appliedDate asc, j.company asc")
    List<JobEntity> findAppliedBetween(@Param("userId") UUID userId, @Param("from") LocalDate from, @Param("to") LocalDate to);

    /** All of the user's jobs on every board, with their column and board loaded. */
    @Query("select j from jobs j join fetch j.column c join fetch c.kanban k "
            + "where k.user.id = :userId")
    List<JobEntity> findAllForUser(@Param("userId") UUID userId);

    /**
     * Jobs with a reminder due, for accounts on Premium that want reminder
     * emails, with a confirmed email: a follow-up date in [followUpFrom, today] or a deadline in
     * [today, deadlineTo], not yet reminded about for that date. Grouped by
     * user, with the board and user loaded.
     */
    @Query("select j from jobs j join fetch j.column c join fetch c.kanban k join fetch k.user u "
            + "where u.premiumUntil > :now and u.reminderEmails = true and u.emailConfirmed = true and k.locked = false and ("
            + "(j.followUpDate between :followUpFrom and :today "
            + "and (j.followUpRemindedFor is null or j.followUpRemindedFor <> j.followUpDate)) "
            + "or (j.deadline between :today and :deadlineTo "
            + "and (j.deadlineRemindedFor is null or j.deadlineRemindedFor <> j.deadline))) "
            + "order by u.id, j.company, j.position")
    List<JobEntity> findDueReminders(
            @Param("now") Instant now,
            @Param("today") LocalDate today,
            @Param("followUpFrom") LocalDate followUpFrom,
            @Param("deadlineTo") LocalDate deadlineTo);

    @Transactional
    @Modifying(clearAutomatically = true)
    @Query("update jobs j set j.followUpRemindedFor = :date where j.id = :id")
    void markFollowUpReminded(@Param("id") UUID id, @Param("date") LocalDate date);

    @Transactional
    @Modifying(clearAutomatically = true)
    @Query("update jobs j set j.deadlineRemindedFor = :date where j.id = :id")
    void markDeadlineReminded(@Param("id") UUID id, @Param("date") LocalDate date);

    /** Finds a job only if it sits on a board owned by the given user. */
    Optional<JobEntity> findByIdAndColumnKanbanUserId(UUID id, UUID userId);
}
