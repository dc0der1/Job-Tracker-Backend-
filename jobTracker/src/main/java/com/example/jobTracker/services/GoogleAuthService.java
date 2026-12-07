package com.example.jobTracker.services;

import com.example.jobTracker.dtos.GoogleLoginRequest;
import com.example.jobTracker.dtos.GoogleLoginResponse;
import com.example.jobTracker.entities.UserEntity;
import com.example.jobTracker.exceptions.InvalidGoogleLoginException;
import com.example.jobTracker.repositories.IUserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.MessageDigest;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Optional;

/**
 * Sign in with Google (OpenID Connect). The frontend runs the authorization
 * code flow and passes Google's ID token here; this verifies it and signs the
 * person in to their account, creating it on their first sign-in.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class GoogleAuthService {

    public static final String INVALID_TOKEN = "We couldn’t verify your Google sign-in. Please try again.";
    public static final String EMAIL_NOT_VERIFIED = "Your Google email address isn’t verified, so it can’t be used to sign in.";

    static final int USERNAME_MIN = 4;
    static final int USERNAME_MAX = 20;

    private final JwtDecoder googleIdTokenDecoder;
    private final IUserRepository userRepository;
    private final JwtService jwtService;

    @Transactional
    public GoogleLoginResponse signIn(GoogleLoginRequest request) {
        Jwt idToken = verify(request);

        String subject = idToken.getSubject();
        String email = idToken.getClaimAsString("email");
        if (subject == null || email == null) throw new InvalidGoogleLoginException(INVALID_TOKEN);
        if (!Boolean.TRUE.equals(idToken.getClaimAsBoolean("email_verified"))) {
            throw new InvalidGoogleLoginException(EMAIL_NOT_VERIFIED);
        }

        // 1) Signed in with Google before.
        Optional<UserEntity> bySubject = userRepository.findByGoogleSubject(subject);
        if (bySubject.isPresent()) return response(bySubject.get(), false);

        // 2) Has an account with this (Google-verified) email: link Google to it.
        Optional<UserEntity> byEmail = userRepository.findByEmailIgnoreCase(email);
        if (byEmail.isPresent()) {
            UserEntity user = byEmail.get();
            user.setGoogleSubject(subject);
            // Google has verified the address, so it's the user's.
            EmailConfirmationService.markConfirmed(user);
            return response(userRepository.save(user), false);
        }

        // 3) New here: create the account. It has no password; Google is how they sign in.
        UserEntity user = new UserEntity(usernameFrom(idToken, email), email.toLowerCase(), null, new ArrayList<>());
        user.setGoogleSubject(subject);
        return response(userRepository.save(user), true);
    }

    private Jwt verify(GoogleLoginRequest request) {
        Jwt idToken;
        try {
            idToken = googleIdTokenDecoder.decode(request.getIdToken());
        } catch (JwtException e) {
            log.warn("Rejected Google ID token: {}", e.getMessage());
            throw new InvalidGoogleLoginException(INVALID_TOKEN);
        }
        // The nonce ties the token to the sign-in the frontend started, so a
        // token captured elsewhere can't be replayed.
        String nonce = idToken.getClaimAsString("nonce");
        if (nonce == null || !MessageDigest.isEqual(
                nonce.getBytes(StandardCharsets.UTF_8), request.getNonce().getBytes(StandardCharsets.UTF_8))) {
            throw new InvalidGoogleLoginException(INVALID_TOKEN);
        }
        return idToken;
    }

    /**
     * The Google name, else the part of the email before "@", fitted to the
     * 4–20 characters usernames allow (with a neutral fallback if both are too short).
     */
    static String usernameFrom(Jwt idToken, String email) {
        String name = Optional.ofNullable(idToken.getClaimAsString("name")).map(String::trim).orElse("");
        if (name.length() < USERNAME_MIN) name = email.substring(0, Math.max(0, email.indexOf('@'))).trim();
        if (name.length() > USERNAME_MAX) name = name.substring(0, USERNAME_MAX).trim();
        if (name.length() < USERNAME_MIN) name = "Trackr user";
        return name;
    }

    private GoogleLoginResponse response(UserEntity user, boolean newUser) {
        return new GoogleLoginResponse(jwtService.generateToken(user), user.getId(), newUser);
    }
}
