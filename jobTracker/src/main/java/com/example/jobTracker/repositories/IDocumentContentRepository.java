package com.example.jobTracker.repositories;

import com.example.jobTracker.entities.DocumentContentEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.UUID;

@Repository
public interface IDocumentContentRepository extends JpaRepository<DocumentContentEntity, UUID> {

    @Modifying(flushAutomatically = true)
    @Query("delete from DocumentContentEntity c where c.id in "
            + "(select d.id from DocumentEntity d where d.folder.id = :folderId)")
    void deleteAllInFolder(@Param("folderId") UUID folderId);
}
