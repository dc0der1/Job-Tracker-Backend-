package com.example.jobTracker.repositories;

import com.example.jobTracker.entities.ColumnEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;
import java.util.UUID;

@Repository
public interface IColumnRepository extends JpaRepository<ColumnEntity, UUID> {

    /** Finds a column only if it sits on a board owned by the given user. */
    Optional<ColumnEntity> findByIdAndKanbanUserId(UUID id, UUID userId);
}
