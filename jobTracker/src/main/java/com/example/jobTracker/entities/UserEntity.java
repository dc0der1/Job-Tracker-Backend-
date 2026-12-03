package com.example.jobTracker.entities;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.jspecify.annotations.NullMarked;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;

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
