package com.example.jobTracker.entities;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;
import java.util.UUID;

/**
 * Lets one browser's Trackr extension add jobs to the account. Made when the
 * user clicks "Connect" on the website; only the SHA-256 of the token is kept.
 */
@Entity(name = "extension_tokens")
@Getter
@Setter
@NoArgsConstructor
public class ExtensionTokenEntity {

    @Id
    private final UUID id = UUID.randomUUID();

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    private UserEntity user;

    /** Hex SHA-256 of the token the extension holds. */
    @Column(nullable = false, length = 64, unique = true)
    private String tokenHash;

    @Column(nullable = false, updatable = false)
    private Instant createdAt = Instant.now();

    /** Updated at most about once an hour, so normal use doesn't write on every request. */
    private Instant lastUsedAt;

    public ExtensionTokenEntity(UserEntity user, String tokenHash) {
        this.user = user;
        this.tokenHash = tokenHash;
    }
}
