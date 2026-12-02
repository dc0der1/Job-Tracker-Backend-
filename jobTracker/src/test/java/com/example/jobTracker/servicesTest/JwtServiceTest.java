package com.example.jobTracker.servicesTest;

import com.example.jobTracker.entities.UserEntity;
import com.example.jobTracker.services.JwtService;
import io.jsonwebtoken.ExpiredJwtException;
import io.jsonwebtoken.MalformedJwtException;
import io.jsonwebtoken.security.SignatureException;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.ArrayList;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrowsExactly;

public class JwtServiceTest {

    private static final String SECRET = "test-secret-key-that-is-at-least-32-bytes-long";
    private static final long ONE_MINUTE = 60_000;

    private final JwtService jwtService = new JwtService(SECRET, ONE_MINUTE);

    private UserEntity createUser(UUID id) {
        UserEntity user = new UserEntity("Test", "test@gmail.com", "hashed", new ArrayList<>());
        ReflectionTestUtils.setField(user, "id", id); // id is normally set by the database
        return user;
    }

    @Test
    void validateToken_withValidToken_returnsUserId() {

        UUID id = UUID.randomUUID();
        String token = jwtService.generateToken(createUser(id));

        assertEquals(id, jwtService.validateToken(token));
    }

    @Test
    void validateToken_withExpiredToken_throwsExpiredJwtException() {

        JwtService expiredService = new JwtService(SECRET, -1000);
        String token = expiredService.generateToken(createUser(UUID.randomUUID()));

        assertThrowsExactly(ExpiredJwtException.class, () -> jwtService.validateToken(token));
    }

    @Test
    void validateToken_signedWithDifferentKey_throwsSignatureException() {

        JwtService otherService = new JwtService("another-secret-key-that-is-also-32-bytes-long", ONE_MINUTE);
        String forgedToken = otherService.generateToken(createUser(UUID.randomUUID()));

        assertThrowsExactly(SignatureException.class, () -> jwtService.validateToken(forgedToken));
    }

    @Test
    void validateToken_withGarbage_throwsMalformedJwtException() {

        assertThrowsExactly(MalformedJwtException.class, () -> jwtService.validateToken("not.a.jwt"));
    }
}
