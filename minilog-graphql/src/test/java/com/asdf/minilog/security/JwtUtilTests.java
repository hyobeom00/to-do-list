package com.asdf.minilog.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.asdf.minilog.entity.Role;
import io.jsonwebtoken.JwtException;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

class JwtUtilTests {

    private JwtUtil jwtUtil;
    private MinilogUserDetails userDetails;

    @BeforeEach
    void setUp() {
        jwtUtil = new JwtUtil();
        String secret =
                Base64.getEncoder()
                        .encodeToString(
                                "minilog-unit-test-jwt-secret-key-32bytes!"
                                        .getBytes(StandardCharsets.UTF_8));
        ReflectionTestUtils.setField(jwtUtil, "secret", secret);
        userDetails =
                new MinilogUserDetails(
                        42L,
                        "alice",
                        "encoded",
                        List.of(new MinilogGrantedAuthority(Role.ROLE_AUTHOR)));
    }

    @Test
    void testGenerateAndValidateToken() {
        String token = jwtUtil.generateToken(userDetails, 42L);

        assertThat(jwtUtil.getUsernameFromToken(token)).isEqualTo("alice");
        assertThat(jwtUtil.getUserIdFromToken(token)).isEqualTo(42L);
        assertThat(jwtUtil.getUserIdFromToken("Bearer " + token)).isEqualTo(42L);
        assertThat(jwtUtil.validateToken(token, userDetails)).isTrue();
    }

    @Test
    void testValidateTokenFailsForDifferentUser() {
        String token = jwtUtil.generateToken(userDetails, 42L);
        MinilogUserDetails other =
                new MinilogUserDetails(
                        99L,
                        "bob",
                        "encoded",
                        List.of(new MinilogGrantedAuthority(Role.ROLE_AUTHOR)));

        assertThat(jwtUtil.validateToken(token, other)).isFalse();
    }

    @Test
    void testMalformedTokenThrowsJwtException() {
        assertThatThrownBy(() -> jwtUtil.getUsernameFromToken("not.a.valid.jwt"))
                .isInstanceOf(JwtException.class);
    }
}
