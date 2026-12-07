package com.example.jobTracker.dtos;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;


@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class CreateUserRequest {

    /** The password rules, shared with ResetPasswordRequest (and mirrored in the frontend's validation.ts). */
    public static final String PASSWORD_PATTERN = "^(?=.*?[A-Z])(?=.*?[a-z])(?=.*?[0-9])(?=.*?[#?!@$%^&*-]).{8,}$";
    public static final String PASSWORD_MESSAGE =
            "Your password has to have all these criteria. At least one upper & lowercase, number, special symbol and 8 characters long.";

    @NotBlank(message = "Username cannot be blank")
    @Size(min = 4, max = 20, message = "Please make sure your name is between 4-20 characters.")
    private String username;

    @NotBlank(message = "Email cannot be blank")
    @Email(message = "Invalid email")
    private String email;

    @NotBlank(message = "Password cannot be empty")
    @Pattern(regexp = PASSWORD_PATTERN, message = PASSWORD_MESSAGE)
    private String password;

    /** From the sign-up form's Cloudflare Turnstile widget; checked by TurnstileVerifier. */
    private String turnstileToken;

    public CreateUserRequest(String username, String email, String password) {
        this(username, email, password, null);
    }
}
