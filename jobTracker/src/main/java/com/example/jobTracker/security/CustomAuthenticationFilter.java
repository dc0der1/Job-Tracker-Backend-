package com.example.jobTracker.security;

import com.example.jobTracker.controllers.ExtensionController;
import com.example.jobTracker.services.ExtensionService;
import com.example.jobTracker.entities.UserEntity;
import com.example.jobTracker.exceptions.UserNotFoundException;
import com.example.jobTracker.services.JwtService;
import com.example.jobTracker.services.PlanLockService;
import com.example.jobTracker.services.UserService;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.web.filter.OncePerRequestFilter;
import io.jsonwebtoken.JwtException;

import java.io.IOException;
import java.util.UUID;

/**
 * Authenticates requests that carry "Authorization: Bearer <JWT>".
 * Created in SecurityConfig and run inside the Spring Security chain only; it's
 * deliberately not a @Component, which would make Spring Boot also register it
 * as a plain servlet filter and run it a second time.
 */
@RequiredArgsConstructor
public class CustomAuthenticationFilter extends OncePerRequestFilter {

    private final UserService userService;
    private final JwtService jwtService;
    private final PlanLockService planLockService;
    private final ExtensionService extensionService;

    /** What the extension's own token may do: see who it is, add jobs, and disconnect itself. */
    static boolean extensionMayCall(HttpServletRequest request) {
        String path = request.getRequestURI();
        String method = request.getMethod();
        return ("GET".equals(method) && path.equals(ExtensionController.BASE + "/me"))
                || ("POST".equals(method) && path.equals(ExtensionController.BASE + "/jobs"))
                || ("POST".equals(method) && path.equals(ExtensionController.BASE + "/disconnect"));
    }

    private void authenticateExtension(
            String token, HttpServletRequest request, HttpServletResponse response, FilterChain filterChain
    ) throws ServletException, IOException {
        if (!extensionMayCall(request)) {
            response.setStatus(401);
            return;
        }
        var connection = extensionService.authenticate(token);
        if (connection.isEmpty()) {
            response.setStatus(401);
            return;
        }
        UserEntity user = connection.get().user();
        if (PlanLockService.needsSync(user)) planLockService.sync(user);
        request.setAttribute(ExtensionController.TOKEN_ID_ATTRIBUTE, connection.get().tokenId());
        SecurityContextHolder.getContext()
                .setAuthentication(new UsernamePasswordAuthenticationToken(user, user.getPassword(), user.getAuthorities()));
        filterChain.doFilter(request, response);
    }

    protected void doFilterInternal(
            @NonNull HttpServletRequest request,
            @NonNull HttpServletResponse response,
            @NonNull FilterChain filterChain
    ) throws ServletException, IOException {
        String authHeader = request.getHeader("Authorization");
        if (authHeader == null || authHeader.isBlank() || !authHeader.startsWith("Bearer ")) {
            filterChain.doFilter(request, response);
            return;
        }

        String token = authHeader.substring("Bearer ".length());

        if (token.startsWith(ExtensionService.TOKEN_PREFIX)) {
            authenticateExtension(token, request, response, filterChain);
            return;
        }

        JwtService.TokenInfo tokenInfo;

        try {
            tokenInfo = jwtService.read(token);
        } catch (JwtException | IllegalArgumentException e) {
            response.setStatus(401);
            logger.error(e.getMessage());
            return;
        }
        UUID userId = tokenInfo.userId();

        // A valid token for an account that no longer exists is just as unusable.
        UserEntity user;
        try {
            user = userService.findUserById(userId);
        } catch (UserNotFoundException e) {
            response.setStatus(401);
            return;
        }

        // Issued before the password last changed: that login has been ended.
        if (!user.acceptsTokenIssuedAt(tokenInfo.issuedAt())) {
            response.setStatus(401);
            return;
        }

        // Premium ended or started since the last request: lock or unlock items
        // before anything reads them.
        if (PlanLockService.needsSync(user)) planLockService.sync(user);

        SecurityContextHolder.getContext()
                .setAuthentication(new UsernamePasswordAuthenticationToken(
                        user, user.getPassword(), user.getAuthorities()
                ));
        filterChain.doFilter(request, response);
    }
}
