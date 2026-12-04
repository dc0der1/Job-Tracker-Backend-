package com.example.jobTracker.repositories;

import com.example.jobTracker.entities.JobEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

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

    /** Finds a job only if it sits on a board owned by the given user. */
    Optional<JobEntity> findByIdAndColumnKanbanUserId(UUID id, UUID userId);
}
