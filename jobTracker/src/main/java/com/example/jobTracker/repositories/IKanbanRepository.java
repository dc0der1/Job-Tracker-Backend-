package com.example.jobTracker.repositories;

import com.example.jobTracker.entities.KanbanEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface IKanbanRepository extends JpaRepository<KanbanEntity, UUID> {

    List<KanbanEntity> findAllByUserId(UUID userId);

    /** Finds a board only if it is owned by the given user. */
    Optional<KanbanEntity> findByIdAndUserId(UUID id, UUID userId);
}
