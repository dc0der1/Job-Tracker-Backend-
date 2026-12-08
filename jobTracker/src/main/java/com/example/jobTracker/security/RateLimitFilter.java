package com.example.jobTracker.security;

import com.example.jobTracker.controllers.ContactController;
import com.example.jobTracker.controllers.UserController;

import com.example.jobTracker.entities.UserEntity;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.NonNull;
import org.springframework.http.MediaType;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.time.Duration;
import java.util.List;
import java.util.function.Predicate;

/**
 * Answers 429 Too Many Requests when a visitor (by IP address) or an account
 * makes requests faster than normal use ever would. Runs after authentication,
 * so per-account limits know who is asking. A request counts against every
 * rule it matches: its specific one (e.g. sign-up) and the general ones.
 */
public class RateLimitFilter extends OncePerRequestFilter {

    public static final String MESSAGE_KEY = "Too many requests";

    enum Scope { IP, USER }

    record Rule(String name, Predicate<HttpServletRequest> matches, Scope scope, int limit, Duration window) {}

    private static Predicate<HttpServletRequest> post(String path) {
        return r -> "POST".equals(r.getMethod()) && path.equals(r.getRequestURI());
    }

    static final List<Rule> RULES = List.of(
            // Accounts: stops scripted sign-ups and password guessing.
            new Rule("register", post("/api/user/register"), Scope.IP, 5, Duration.ofHours(1)),
            new Rule("login", post("/api/user/login"), Scope.IP, 20, Duration.ofMinutes(15)),
            new Rule("google", post("/api/user/google"), Scope.IP, 20, Duration.ofMinutes(15)),
            // Forgot password: a few emails per visitor (and per address, in PasswordResetService),
            // and few enough tries at a reset token that guessing one is hopeless anyway.
            new Rule("forgot", post("/api/user/password/forgot"), Scope.IP, 5, Duration.ofHours(1)),
            new Rule("reset", post("/api/user/password/reset"), Scope.IP, 10, Duration.ofMinutes(15)),
            // The contact form emails the support inbox: a handful per hour is plenty.
            new Rule("contact", post(ContactController.PATH), Scope.IP, 5, Duration.ofHours(1)),
            new Rule("confirm", post(UserController.CONFIRM_EMAIL_PATH), Scope.IP, 10, Duration.ofMinutes(15)),
            // A new "confirm your email" link: a few per hour, so nobody can flood an inbox.
            new Rule("confirm-resend", post("/api/account/email/confirmation"), Scope.USER, 3, Duration.ofHours(1)),
            // The extension: new browser connections, and the jobs it adds.
            new Rule("extension-connect", post("/api/extension/connect"), Scope.USER, 10, Duration.ofHours(1)),
            new Rule("extension-job", post("/api/extension/jobs"), Scope.USER, 120, Duration.ofHours(1)),
            // Uploads and new boards/folders/columns/jobs: the requests that add data.
            new Rule("upload", post("/api/document/upload-url"), Scope.USER, 30, Duration.ofHours(1)),
            new Rule("create", r -> "POST".equals(r.getMethod()) && r.getRequestURI().endsWith("/create"),
                    Scope.USER, 120, Duration.ofHours(1)),
            // Everything else: far above what clicking around the app needs.
            new Rule("account", r -> true, Scope.USER, 300, Duration.ofMinutes(1)),
            new Rule("ip", r -> true, Scope.IP, 600, Duration.ofMinutes(1))
    );

    private final RateLimiter limiter;
    private final List<Rule> rules;

    public RateLimitFilter(RateLimiter limiter) {
        this(limiter, RULES);
    }

    RateLimitFilter(RateLimiter limiter, List<Rule> rules) {
        this.limiter = limiter;
        this.rules = rules;
    }

    @Override
    protected void doFilterInternal(
            @NonNull HttpServletRequest request,
            @NonNull HttpServletResponse response,
            @NonNull FilterChain filterChain
    ) throws ServletException, IOException {
        String ip = ClientIpFilter.of(request);
        String user = currentUserId();
        for (Rule rule : rules) {
            if (!rule.matches().test(request)) continue;
            String who = rule.scope() == Scope.IP ? ip : user;
            if (who == null) continue;
            long retryAfter = limiter.tryAcquire(rule.name() + ":" + who, rule.limit(), rule.window());
            if (retryAfter > 0) {
                reject(response, retryAfter);
                return;
            }
        }
        filterChain.doFilter(request, response);
    }

    private static String currentUserId() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        return auth != null && auth.getPrincipal() instanceof UserEntity user ? user.getId().toString() : null;
    }

    private static void reject(HttpServletResponse response, long retryAfterSeconds) throws IOException {
        response.setStatus(429);
        response.setHeader("Retry-After", Long.toString(retryAfterSeconds));
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.setCharacterEncoding("UTF-8");
        response.getWriter().write("{\"" + MESSAGE_KEY + "\":\"" + message(retryAfterSeconds) + "\"}");
    }

    /** "…try again in a minute." / "…in 12 minutes." */
    static String message(long retryAfterSeconds) {
        long minutes = (retryAfterSeconds + 59) / 60;
        String when = minutes <= 1 ? "a minute" : minutes + " minutes";
        return "You’re doing that too often. Please try again in " + when + ".";
    }
}
