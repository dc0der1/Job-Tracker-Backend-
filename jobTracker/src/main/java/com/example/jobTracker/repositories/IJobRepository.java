package com.example.jobTracker.repositories;

import com.example.jobTracker.entities.JobEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;
import java.util.UUID;

@Repository
public interface IJobRepository extends JpaRepository<JobEntity, UUID> {

    /** Finds a job only if it sits on a board owned by the given user. */
    Optional<JobEntity> findByIdAndColumnKanbanUserId(UUID id, UUID userId);
}
