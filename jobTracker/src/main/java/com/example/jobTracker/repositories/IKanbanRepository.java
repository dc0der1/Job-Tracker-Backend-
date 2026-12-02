package com.example.jobTracker.repositories;

import com.example.jobTracker.entities.KanbanEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.UUID;

@Repository
public interface IKanbanRepository extends JpaRepository<KanbanEntity, UUID> {
}
