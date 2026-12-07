package com.example.jobTracker.services;

import com.example.jobTracker.email.AccountEmail;
import com.example.jobTracker.email.EmailException;
import com.example.jobTracker.email.EmailSender;
import com.example.jobTracker.entities.UserEntity;
import com.example.jobTracker.exceptions.InvalidConfirmLinkException;
import com.example.jobTracker.repositories.IUserRepository;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * "Confirm your email" after signing up with a password. The account works
 * right away; reminder emails wait until the address is confirmed, so Trackr
 * doesn't keep mailing an address nobody has shown is theirs.
 *
 * <p>The link's token is 32 random bytes; only its SHA-256 is stored. Asking
 * for a new email replaces the previous link.
 */
@Slf4j
@Service
public class EmailConfirmationService {

    public static final String INVALID_LINK =
            "This confirmation link has already been used or isn’t valid. If your email still isn’t confirmed, send a new link from your boards page.";

    private final IUserRepository userRepository;
    private final EmailSender emailSender;
    private final String appUrl;
    private final String supportEmail;

    public EmailConfirmationService(
            IUserRepository userRepository,
            EmailSender emailSender,
            @Value("${app.url:http://localhost:3000}") String appUrl,
            @Value("${email.support:}") String supportEmail
    ) {
        this.userRepository = userRepository;
        this.emailSender = emailSender;
        this.appUrl = appUrl.replaceAll("/+$", "");
        this.supportEmail = supportEmail;
    }

    /**
     * Marks the email unconfirmed and sends a new confirmation link. Does
     * nothing for an account that's already confirmed. A failed email is
     * logged; the user can ask for another.
     */
    @Transactional
    public void sendLink(UserEntity user) {
        UserEntity fresh = userRepository.findById(user.getId()).orElseThrow();
        if (fresh.isEmailConfirmed()) return;
        String token = SecureTokens.newToken();
        fresh.setEmailConfirmTokenHash(SecureTokens.sha256(token));
        userRepository.save(fresh);
        try {
            emailSender.send(AccountEmail.confirmEmail(fresh.getEmail(), fresh.getUsername(),
                    appUrl + "/confirm-email?token=" + token, appUrl, supportEmail));
        } catch (EmailException e) {
            log.error("Couldn't send the confirmation email to user {}: {}", fresh.getId(), e.getMessage());
        }
    }

    /** From the email's link: the address is confirmed. */
    @Transactional
    public void confirm(String token) {
        UserEntity user = userRepository.findByEmailConfirmTokenHash(SecureTokens.sha256(token.trim()))
                .orElseThrow(() -> new InvalidConfirmLinkException(INVALID_LINK));
        markConfirmed(user);
        userRepository.save(user);
    }

    /** For other proofs that the address is the user's (Google, a password reset by email). Doesn't save. */
    public static void markConfirmed(UserEntity user) {
        user.setEmailConfirmed(true);
        user.setEmailConfirmTokenHash(null);
    }
}
