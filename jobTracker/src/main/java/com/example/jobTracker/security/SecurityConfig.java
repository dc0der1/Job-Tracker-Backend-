package com.example.jobTracker.security;

import com.example.jobTracker.services.ExtensionService;
import com.example.jobTracker.controllers.BillingController;
import com.example.jobTracker.controllers.ReminderController;
import com.example.jobTracker.controllers.ContactController;
import com.example.jobTracker.controllers.UserController;
import com.example.jobTracker.services.JwtService;
import com.example.jobTracker.services.PlanLockService;
import com.example.jobTracker.services.UserService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.authentication.AuthenticationProvider;
import org.springframework.security.authentication.dao.DaoAuthenticationProvider;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.userdetails.UserDetailsPasswordService;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.client.web.OAuth2LoginAuthenticationFilter;
import org.springframework.security.config.Customizer;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.header.writers.ReferrerPolicyHeaderWriter;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

import java.util.List;

@Configuration
@EnableWebSecurity
public class SecurityConfig {

    @Bean
    public SecurityFilterChain filterChain(
            HttpSecurity http,
            JwtService jwtService,
            UserService userService,
            PlanLockService planLockService,
            ExtensionService extensionService,
            @Value("${api.proxy-secret:}") String proxySecret,
            @Value("${rate-limit.enabled:true}") boolean rateLimitEnabled
    ) {
        CustomAuthenticationFilter authentication = new CustomAuthenticationFilter(userService, jwtService, planLockService, extensionService);
        http
                // CSRF protection is off on purpose. CSRF abuses credentials a browser
                // sends automatically (cookies). This API is authenticated only by the
                // "Authorization: Bearer" header, which browsers never add by themselves,
                // so a cross-site request can't carry the user's identity. The session
                // cookie lives in the Next.js app, which protects it (SameSite=Lax cookie,
                // Origin checks on server actions).
                .csrf(AbstractHttpConfigurer::disable)
                // Only the origins in cors.allowed-origins may call this API from a browser.
                .cors(Customizer.withDefaults())
                .headers(headers -> headers
                        // JSON never needs to load anything or be framed.
                        .contentSecurityPolicy(csp -> csp.policyDirectives("default-src 'none'; frame-ancestors 'none'"))
                        .referrerPolicy(referrer -> referrer.policy(ReferrerPolicyHeaderWriter.ReferrerPolicy.NO_REFERRER)))
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers("/api/user/register").permitAll()
                        .requestMatchers("/api/user/login").permitAll()
                        .requestMatchers("/api/user/google").permitAll()
                        // Forgot password: the email form, and the new password with the link's token.
                        .requestMatchers(UserController.FORGOT_PATH, UserController.RESET_PATH, UserController.CONFIRM_EMAIL_PATH, ContactController.PATH).permitAll()
                        // Checked by their own secrets: Cloud Scheduler's, and the email link's token.
                        .requestMatchers(ReminderController.RUN_PATH).permitAll()
                        .requestMatchers("/api/reminders/unsubscribe").permitAll()
                        // Stripe's webhook, checked by its signature.
                        .requestMatchers(BillingController.WEBHOOK_PATH).permitAll()
                        .anyRequest().authenticated())
                .sessionManagement(session -> session
                        .sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .addFilterBefore(authentication, OAuth2LoginAuthenticationFilter.class)
                // First: refuse requests that didn't come through the frontend (when
                // api.proxy-secret is set) and work out the visitor's IP address.
                .addFilterBefore(new ClientIpFilter(proxySecret), CustomAuthenticationFilter.class);
        if (rateLimitEnabled) {
            // After authentication, so per-account limits know the account.
            http.addFilterAfter(new RateLimitFilter(new RateLimiter()), CustomAuthenticationFilter.class);
        }
        return http.build();
    }

    /**
     * CORS: which websites may call this API from JavaScript in a browser.
     * Today the browser never calls it directly (Next.js does, server-side, where
     * CORS doesn't apply); this keeps it locked to the frontend's origin anyway.
     * No credentials (cookies) are allowed: the API uses the Authorization header.
     */
    @Bean
    public CorsConfigurationSource corsConfigurationSource(
            @Value("${cors.allowed-origins:http://localhost:3000}") List<String> allowedOrigins
    ) {
        CorsConfiguration config = new CorsConfiguration();
        config.setAllowedOrigins(allowedOrigins);
        config.setAllowedMethods(List.of("GET", "POST", "PUT", "PATCH", "DELETE"));
        config.setAllowedHeaders(List.of("Authorization", "Content-Type", "Accept"));
        config.setExposedHeaders(List.of("Location", "Content-Disposition"));
        config.setAllowCredentials(false);
        config.setMaxAge(3600L);

        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/api/**", config);
        return source;
    }

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder(12);
    }

    @Bean
    public AuthenticationProvider authenticationProvider(UserDetailsService userDetailsService, PasswordEncoder passwordEncoder) {
        DaoAuthenticationProvider provider = new DaoAuthenticationProvider(userDetailsService);
        provider.setPasswordEncoder(passwordEncoder);
        return provider;
    }
}
