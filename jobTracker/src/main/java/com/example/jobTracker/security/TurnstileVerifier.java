package com.example.jobTracker.security;

import com.example.jobTracker.exceptions.CaptchaException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import java.net.http.HttpClient;
import java.time.Duration;
import java.util.Map;

/**
 * Checks Cloudflare Turnstile tokens (the "are you human" check on the sign-up
 * form) with Cloudflare. Without a secret key configured (local development,
 * tests) every token is accepted.
 */
@Slf4j
@Component
public class TurnstileVerifier {

    public static final String MISSING = "Please complete the check that you’re human, then try again.";
    public static final String FAILED = "We couldn’t confirm you’re human. Please try the check again.";
    public static final String UNAVAILABLE = "We couldn’t check that you’re human right now. Please try again in a moment.";

    private final String secret;
    private final RestClient client;

    public TurnstileVerifier(
            @Value("${turnstile.secret-key:}") String secret,
            @Value("${turnstile.verify-url:https://challenges.cloudflare.com/turnstile/v0/siteverify}") String verifyUrl
    ) {
        this.secret = secret;
        JdkClientHttpRequestFactory factory = new JdkClientHttpRequestFactory(
                HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build());
        factory.setReadTimeout(Duration.ofSeconds(10));
        this.client = RestClient.builder().requestFactory(factory).baseUrl(verifyUrl).build();
        if (!isEnabled()) log.warn("Turnstile isn't configured (TURNSTILE_SECRET_KEY): sign-ups aren't checked for bots.");
    }

    public boolean isEnabled() {
        return secret != null && !secret.isBlank();
    }

    /** Throws {@link CaptchaException} unless Cloudflare confirms the token. */
    public void verify(String token, String clientIp) {
        if (!isEnabled()) return;
        if (token == null || token.isBlank()) throw new CaptchaException(MISSING);

        MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
        form.add("secret", secret);
        form.add("response", token);
        if (clientIp != null) form.add("remoteip", clientIp);

        Map<?, ?> result;
        try {
            result = client.post()
                    .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                    .body(form)
                    .retrieve()
                    .body(Map.class);
        } catch (RestClientException e) {
            // Fail closed: when the check can't run, a bot mustn't get through either.
            log.warn("Turnstile check failed: {}", e.getMessage());
            throw new CaptchaException(UNAVAILABLE);
        }
        if (result == null || !Boolean.TRUE.equals(result.get("success"))) {
            log.info("Turnstile rejected a token: {}", result == null ? "no response" : result.get("error-codes"));
            throw new CaptchaException(FAILED);
        }
    }
}
