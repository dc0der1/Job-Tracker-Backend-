package com.example.jobTracker.repositories;

import com.example.jobTracker.entities.UserEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface IUserRepository extends JpaRepository<UserEntity, UUID> {

    Optional<UserEntity> findByEmail(String email);

    Optional<UserEntity> findByEmailIgnoreCase(String email);

    Optional<UserEntity> findByGoogleSubject(String googleSubject);

    Optional<UserEntity> findByStripeCustomerId(String stripeCustomerId);

    Optional<UserEntity> findByPasswordResetTokenHash(String passwordResetTokenHash);

    Optional<UserEntity> findByEmailConfirmTokenHash(String emailConfirmTokenHash);

    @Transactional
    @Modifying(clearAutomatically = true)
    @Query("update users u set u.reminderEmails = :on where u.id = :id")
    void setReminderEmails(@Param("id") UUID id, @Param("on") boolean on);

    /** Sets the unsubscribe token unless the user already has one; 1 if it was set. */
    @Transactional
    @Modifying(clearAutomatically = true)
    @Query("update users u set u.reminderToken = :token where u.id = :id and u.reminderToken is null")
    int setReminderTokenIfMissing(@Param("id") UUID id, @Param("token") String token);

    /** Turns reminder emails off for the user the unsubscribe token belongs to; 1 if found. */
    @Transactional
    @Modifying(clearAutomatically = true)
    @Query("update users u set u.reminderEmails = false where u.reminderToken = :token")
    int unsubscribe(@Param("token") String token);

    /** Records the free plan's lock state without merging the whole (possibly detached) user. */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("update users u set u.locksAppliedAt = :at, u.freeChoiceUsed = :used where u.id = :id")
    void setLockState(@Param("id") UUID id, @Param("at") Instant locksAppliedAt, @Param("used") boolean freeChoiceUsed);
}
