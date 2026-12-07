package com.example.jobTracker.services;

import com.example.jobTracker.dtos.LoginResponse;
import com.example.jobTracker.email.AccountEmail;
import com.example.jobTracker.email.Email;
import com.example.jobTracker.email.EmailException;
import com.example.jobTracker.email.EmailSender;
import com.example.jobTracker.entities.UserEntity;
import com.example.jobTracker.exceptions.InvalidResetLinkException;
import com.example.jobTracker.repositories.IUserRepository;
import com.example.jobTracker.security.RateLimiter;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.IncorrectResultSizeDataAccessException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Base64;
import java.util.HexFormat;
import java.util.Locale;
import java.util.Optional;

/**
 * "Forgot password": emails a link with a one-time token, and sets the new
 * password when the link is used.
 *
 * <ul>
 *   <li>Asking for a link answers the same whether or not the email has an
 *       account, so the form can't be used to find out who uses Trackr.</li>
 *   <li>The token is 32 random bytes; only its SHA-256 is stored. It works
 *       once, for {@link #LINK_VALID}.</li>
 *   <li>Setting the new password ends every other login (see
 *       UserEntity.sessionsValidAfter) and emails the owner about it.</li>
 * </ul>
 */
@Slf4j
@Service
public class PasswordResetService {

    public static final Duration LINK_VALID = Duration.ofMinutes(30);
    public static final String INVALID_LINK = "This reset link is invalid or has expired. Please ask for a new one.";

    /** Emails per address per hour, so nobody can flood someone's inbox. */
    static final int EMAILS_PER_HOUR = 3;

    private final IUserRepository userRepository;
    private final EmailSender emailSender;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final String appUrl;
    private final String supportEmail;
    private final RateLimiter perAddress = new RateLimiter();
    private final SecureRandom random = new SecureRandom();

    public PasswordResetService(
            IUserRepository userRepository,
            EmailSender emailSender,
            PasswordEncoder passwordEncoder,
            JwtService jwtService,
            @Value("${app.url:http://localhost:3000}") String appUrl,
            @Value("${email.support:}") String supportEmail
    ) {
        this.userRepository = userRepository;
        this.emailSender = emailSender;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
        this.appUrl = appUrl.replaceAll("/+$", "");
        this.supportEmail = supportEmail;
    }

    /** Emails a reset link (or, for Google accounts, how to sign in). Quietly does nothing for unknown emails. */
    @Transactional
    public void requestReset(String email) {
        String address = email.trim();
        if (perAddress.tryAcquire(address.toLowerCase(Locale.ROOT), EMAILS_PER_HOUR, Duration.ofHours(1)) > 0) {
            log.info("Password reset emails to one address limited for this hour");
            return;
        }
        Optional<UserEntity> found = findByEmail(address);
        if (found.isEmpty()) return;
        UserEntity user = found.get();

        Email message;
        if (user.getPassword() == null) {
            message = AccountEmail.signsInWithGoogle(user.getEmail(), user.getUsername(), appUrl, supportEmail);
        } else {
            String token = newToken();
            user.setPasswordResetTokenHash(sha256(token));
            user.setPasswordResetExpiresAt(Instant.now().plus(LINK_VALID));
            userRepository.save(user);
            message = AccountEmail.resetLink(user.getEmail(), user.getUsername(),
                    appUrl + "/reset-password?token=" + token, (int) LINK_VALID.toMinutes(), appUrl, supportEmail);
        }
        send(message, user);
    }

    /** Sets the new password, ends every other login, and logs this browser in. */
    @Transactional
    public LoginResponse resetPassword(String token, String newPassword) {
        UserEntity user = userRepository.findByPasswordResetTokenHash(sha256(token.trim()))
                .filter(u -> u.getPasswordResetExpiresAt() != null && u.getPasswordResetExpiresAt().isAfter(Instant.now()))
                .orElseThrow(() -> new InvalidResetLinkException(INVALID_LINK));

        user.setPassword(passwordEncoder.encode(newPassword));
        user.setPasswordResetTokenHash(null);
        user.setPasswordResetExpiresAt(null);
        // Login tokens carry their time in whole seconds; the one issued below counts, earlier ones don't.
        user.setSessionsValidAfter(Instant.now().truncatedTo(ChronoUnit.SECONDS));
        userRepository.save(user);

        send(AccountEmail.passwordChanged(user.getEmail(), user.getUsername(), appUrl, supportEmail), user);
        return new LoginResponse(jwtService.generateToken(user), user.getId());
    }

    /** Emails are matched as typed first; otherwise ignoring case, if that finds exactly one account. */
    private Optional<UserEntity> findByEmail(String address) {
        Optional<UserEntity> exact = userRepository.findByEmail(address);
        if (exact.isPresent()) return exact;
        try {
            return userRepository.findByEmailIgnoreCase(address);
        } catch (IncorrectResultSizeDataAccessException e) {
            return Optional.empty();
        }
    }

    private void send(Email message, UserEntity user) {
        try {
            emailSender.send(message);
        } catch (EmailException e) {
            // The answer stays the same, so the form doesn't reveal which accounts exist.
            log.error("Couldn't send \"{}\" to user {}: {}", message.subject(), user.getId(), e.getMessage());
        }
    }

    private String newToken() {
        byte[] bytes = new byte[32];
        random.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    static String sha256(String token) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(token.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
