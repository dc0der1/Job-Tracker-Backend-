package com.example.jobTracker.security;

import com.example.jobTracker.controllers.BillingController;
import com.example.jobTracker.controllers.ReminderController;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.NonNull;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.regex.Pattern;

/**
 * Works out which visitor a request is for, so rate limits and the human
 * check can use their IP address.
 *
 * <p>In production every request comes from the Next.js frontend's servers
 * (Netlify), so the connection's address is Netlify's, the same for everyone.
 * The frontend therefore sends the visitor's address in {@code X-Client-IP},
 * with a secret shared between the two ({@code X-Proxy-Secret}) proving the
 * header is genuine. When the secret is configured, requests without it are
 * refused: the API only answers the frontend, so nobody can skip the limits
 * by calling it directly with made-up addresses.
 *
 * <p>Without a configured secret (local development, tests) the connection's
 * address is used and every request is let through.
 */
public class ClientIpFilter extends OncePerRequestFilter {

    public static final String SECRET_HEADER = "X-Proxy-Secret";
    public static final String CLIENT_IP_HEADER = "X-Client-IP";
    private static final String ATTRIBUTE = ClientIpFilter.class.getName() + ".ip";
    /** IPv4 or IPv6 characters only, so the value is safe to use as a key or send on. */
    private static final Pattern IP = Pattern.compile("[0-9A-Fa-f:.]{2,45}");

    /** Null when no secret is configured. */
    private final byte[] secret;

    public ClientIpFilter(String secret) {
        this.secret = secret == null || secret.isBlank() ? null : secret.getBytes(StandardCharsets.UTF_8);
    }

    /** The visitor's IP address for this request. */
    public static String of(HttpServletRequest request) {
        Object ip = request.getAttribute(ATTRIBUTE);
        return ip != null ? ip.toString() : request.getRemoteAddr();
    }

    /**
     * Cloud Scheduler calls the daily reminder run directly, not through the
     * frontend; that endpoint checks its own secret instead.
     */
    @Override
    protected boolean shouldNotFilter(@NonNull HttpServletRequest request) {
        // Called by Cloud Scheduler and Stripe directly, not through the frontend.
        String path = request.getRequestURI();
        return ReminderController.RUN_PATH.equals(path) || BillingController.WEBHOOK_PATH.equals(path);
    }

    @Override
    protected void doFilterInternal(
            @NonNull HttpServletRequest request,
            @NonNull HttpServletResponse response,
            @NonNull FilterChain filterChain
    ) throws ServletException, IOException {
        String ip = request.getRemoteAddr();
        if (secret != null) {
            String given = request.getHeader(SECRET_HEADER);
            if (given == null || !MessageDigest.isEqual(given.getBytes(StandardCharsets.UTF_8), secret)) {
                response.setStatus(HttpServletResponse.SC_FORBIDDEN);
                return;
            }
            String forwarded = request.getHeader(CLIENT_IP_HEADER);
            if (forwarded != null && IP.matcher(forwarded).matches()) ip = forwarded;
        }
        request.setAttribute(ATTRIBUTE, ip);
        filterChain.doFilter(request, response);
    }
}
