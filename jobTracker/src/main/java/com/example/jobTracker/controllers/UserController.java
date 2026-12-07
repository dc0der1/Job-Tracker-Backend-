package com.example.jobTracker.controllers;

import com.example.jobTracker.dtos.ConfirmEmailRequest;
import com.example.jobTracker.dtos.CreateUserRequest;
import com.example.jobTracker.dtos.ForgotPasswordRequest;
import com.example.jobTracker.dtos.ResetPasswordRequest;
import com.example.jobTracker.dtos.GoogleLoginRequest;
import com.example.jobTracker.dtos.LoginRequest;
import com.example.jobTracker.dtos.UserResponse;
import com.example.jobTracker.entities.UserEntity;
import com.example.jobTracker.security.ClientIpFilter;
import com.example.jobTracker.security.TurnstileVerifier;
import com.example.jobTracker.services.EmailConfirmationService;
import com.example.jobTracker.services.GoogleAuthService;
import com.example.jobTracker.services.PasswordResetService;
import com.example.jobTracker.services.UserService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.net.URI;

@RestController
@RequestMapping("/api/user")
@RequiredArgsConstructor
public class UserController {

    private final UserService userService;
    private final GoogleAuthService googleAuthService;
    private final TurnstileVerifier turnstile;
    private final PasswordResetService passwordResetService;
    private final EmailConfirmationService emailConfirmationService;

    public static final String FORGOT_PATH = "/api/user/password/forgot";
    public static final String RESET_PATH = "/api/user/password/reset";
    public static final String CONFIRM_EMAIL_PATH = "/api/user/email/confirm";

    /** Needs a Turnstile token from the sign-up form's human check (when Turnstile is configured). */
    @PostMapping("/register")
    public ResponseEntity<?> registerUser(@RequestBody @Valid CreateUserRequest request, HttpServletRequest http) {
        turnstile.verify(request.getTurnstileToken(), ClientIpFilter.of(http));
        UserEntity user = userService.createUser(request);
        emailConfirmationService.sendLink(user);
        return ResponseEntity.created(URI.create("/api/user/register"))
                .body(UserResponse.fromModel(user));
    }

    @PostMapping("/login")
    public ResponseEntity<?> loginUser(@RequestBody LoginRequest request) {
        return ResponseEntity.ok().body(userService.signInUser(request));
    }

    /**
     * Sign in (or sign up) with Google: verifies the Google ID token and
     * returns this app's JWT, plus whether the account was just created.
     */
    @PostMapping("/google")
    public ResponseEntity<?> loginWithGoogle(@RequestBody @Valid GoogleLoginRequest request) {
        return ResponseEntity.ok().body(googleAuthService.signIn(request));
    }

    /**
     * Emails a link to reset the password. Always 204, whether or not the email
     * has an account, so this can't be used to find out who uses Trackr.
     */
    @PostMapping("/password/forgot")
    public ResponseEntity<Void> forgotPassword(@RequestBody @Valid ForgotPasswordRequest request, HttpServletRequest http) {
        turnstile.verify(request.turnstileToken(), ClientIpFilter.of(http));
        passwordResetService.requestReset(request.email());
        return ResponseEntity.noContent().build();
    }

    /** Sets a new password with the link's token, and answers with a login token like /login does. */
    @PostMapping("/password/reset")
    public ResponseEntity<?> resetPassword(@RequestBody @Valid ResetPasswordRequest request) {
        return ResponseEntity.ok().body(passwordResetService.resetPassword(request.token(), request.password()));
    }

    /** From the "confirm your email" link. Needs no login: the token is the proof. */
    @PostMapping("/email/confirm")
    public ResponseEntity<Void> confirmEmail(@RequestBody @Valid ConfirmEmailRequest request) {
        emailConfirmationService.confirm(request.token());
        return ResponseEntity.noContent().build();
    }
}
