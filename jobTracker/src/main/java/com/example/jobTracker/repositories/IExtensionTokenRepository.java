package com.example.jobTracker.repositories;

import com.example.jobTracker.entities.ExtensionTokenEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface IExtensionTokenRepository extends JpaRepository<ExtensionTokenEntity, UUID> {

    @Query("select t from extension_tokens t join fetch t.user where t.tokenHash = :hash")
    Optional<ExtensionTokenEntity> findByTokenHashWithUser(@Param("hash") String hash);

    List<ExtensionTokenEntity> findAllByUserIdOrderByCreatedAtAsc(UUID userId);

    long countByUserId(UUID userId);

    @Modifying
    @Query("delete from extension_tokens t where t.user.id = :userId")
    void deleteAllForUser(@Param("userId") UUID userId);
}
