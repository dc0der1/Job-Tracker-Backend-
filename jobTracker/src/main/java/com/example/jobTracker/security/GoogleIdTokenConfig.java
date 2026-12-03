package com.example.jobTracker.security;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator;
import org.springframework.security.oauth2.jwt.JwtClaimNames;
import org.springframework.security.oauth2.jwt.JwtClaimValidator;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtTimestampValidator;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;

import java.util.Collection;
import java.util.List;

/**
 * Verifies Google ID tokens (OpenID Connect): the signature against Google's
 * published keys, that Google issued it, that it was issued to this app
 * (audience = our client id) and that it hasn't expired.
 */
@Configuration
public class GoogleIdTokenConfig {

    @Bean
    public JwtDecoder googleIdTokenDecoder(
            @Value("${google.client-id}") String clientId,
            @Value("${google.jwk-set-uri:https://www.googleapis.com/oauth2/v3/certs}") String jwkSetUri,
            @Value("${google.issuers:https://accounts.google.com,accounts.google.com}") List<String> issuers
    ) {
        NimbusJwtDecoder decoder = NimbusJwtDecoder.withJwkSetUri(jwkSetUri).build();
        decoder.setJwtValidator(new DelegatingOAuth2TokenValidator<>(
                new JwtTimestampValidator(),
                new JwtClaimValidator<Object>(JwtClaimNames.ISS, iss -> iss != null && issuers.contains(iss.toString())),
                new JwtClaimValidator<Collection<String>>(JwtClaimNames.AUD,
                        aud -> !clientId.isBlank() && aud != null && aud.contains(clientId))
        ));
        return decoder;
    }
}
