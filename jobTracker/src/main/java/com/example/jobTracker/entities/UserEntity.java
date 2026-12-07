package com.example.jobTracker.entities;

import jakarta.persistence.*;
import org.hibernate.annotations.ColumnDefault;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.jspecify.annotations.NullMarked;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;

import java.time.Instant;
import java.util.Collection;
import java.util.Date;
import java.util.List;
import java.util.UUID;

@Entity(name = "users")
@Getter
@Setter
@AllArgsConstructor
@NoArgsConstructor
public class UserEntity implements UserDetails {

    @Id
    private final UUID id = UUID.randomUUID();
    private String username;

    @Column(unique = true)
    private String email;
    /** Null for accounts that only sign in with Google. */
    private String password;

    /**
     * Google's id for this person (the ID token's "sub" claim), set once they
     * sign in with Google. Unlike the email, it never changes.
     */
    @Column(unique = true)
    private String googleSubject;

    @Column(updatable = false)
    private final Date createdAt = new Date();

    /**
     * Premium lasts until this moment; null or past means the free plan. A
     * payment (or a manual grant) moves it forward, so passes, monthly and
     * yearly subscriptions all work the same way.
     */
    private Instant premiumUntil;

    /**
     * When the free plan's limits were last applied (items beyond them locked).
     * Null while on Premium, or before the first request on the free plan.
     */
    private Instant locksAppliedAt;

    /** The one-time "choose what to keep" (or "keep the oldest") since Premium ended has been used. */
    @ColumnDefault("false")
    @Column(nullable = false)
    private boolean freeChoiceUsed;

    /** Follow-up and deadline reminder emails (Premium) are wanted. On by default. */
    @ColumnDefault("true")
    @Column(nullable = false)
    private boolean reminderEmails = true;

    /** Secret in each reminder email's unsubscribe link; created with the first email. */
    @Column(length = 64, unique = true)
    private String reminderToken;

    /** The customer in Stripe, created the first time the user goes to checkout. */
    @Column(length = 64, unique = true)
    private String stripeCustomerId;

    /** The latest Premium subscription in Stripe, and what Stripe last said about it. */
    @Column(length = 64)
    private String stripeSubscriptionId;

    /** Stripe's status for that subscription: active, past_due, canceled… */
    @Column(length = 32)
    private String subscriptionStatus;

    @Enumerated(EnumType.STRING)
    @Column(length = 10)
    private com.example.jobTracker.billing.BillingInterval billingInterval;

    /** Cancelled, but paid for until the end of the period. */
    @ColumnDefault("false")
    @Column(nullable = false)
    private boolean subscriptionCancelling;

    /**
     * SHA-256 (hex) of the token in the latest "reset your password" link. Only
     * the hash is stored, so the database alone can't be used to reset anyone's
     * password. Cleared when the link is used.
     */
    @Column(length = 64, unique = true)
    private String passwordResetTokenHash;

    /** When that link stops working. */
    private Instant passwordResetExpiresAt;

    /**
     * Login tokens issued before this moment are refused: set when the password
     * changes, which logs the account out everywhere else. Null: all are fine.
     */
    private Instant sessionsValidAfter;

    /**
     * The owner has shown the email is theirs: clicked the confirmation link,
     * signed in with Google, or reset the password by email. Accounts from
     * before confirmation existed count as confirmed. Reminder emails wait for it.
     */
    @ColumnDefault("true")
    @Column(nullable = false)
    private boolean emailConfirmed = true;

    /** SHA-256 (hex) of the token in the latest "confirm your email" link; cleared when it's used. */
    @Column(length = 64, unique = true)
    private String emailConfirmTokenHash;

    /** Whether a login token issued at that moment still counts (see sessionsValidAfter). */
    public boolean acceptsTokenIssuedAt(Instant issuedAt) {
        return sessionsValidAfter == null || (issuedAt != null && !issuedAt.isBefore(sessionsValidAfter));
    }

    /** The plan in effect right now. */
    public Plan currentPlan() {
        return premiumUntil != null && premiumUntil.isAfter(Instant.now()) ? Plan.PREMIUM : Plan.FREE;
    }

    @OneToMany
    @JoinColumn(name = "user_id")
    private List<KanbanEntity> kanbans;

    public UserEntity(String username, String email, String password, List<KanbanEntity> kanbans) {
        this.username = username;
        this.email = email;
        this.password = password;
        this.kanbans = kanbans;
    }

    @Override
    @NullMarked
    public Collection<? extends GrantedAuthority> getAuthorities() {
        return List.of();
    }

    @Override
    public boolean isAccountNonExpired() {
        return UserDetails.super.isAccountNonExpired();
    }

    @Override
    public boolean isAccountNonLocked() {
        return UserDetails.super.isAccountNonLocked();
    }

    @Override
    public boolean isCredentialsNonExpired() {
        return UserDetails.super.isCredentialsNonExpired();
    }

    @Override
    public boolean isEnabled() {
        return UserDetails.super.isEnabled();
    }
}
