package com.asdf.minilog.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verify;

import com.asdf.minilog.entity.Role;
import com.asdf.minilog.service.RefreshTokenService;
import io.jsonwebtoken.MalformedJwtException;
import io.jsonwebtoken.security.SignatureException;
import jakarta.servlet.FilterChain;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;

@ExtendWith(MockitoExtension.class)
class JwtRequestFilterTests {

    @Mock private UserDetailsService userDetailsService;
    @Mock private JwtUtil jwtUtil;
    @Mock private RefreshTokenService refreshTokenService;
    @Mock private ObjectProvider<RefreshTokenService> refreshTokenServiceProvider;
    @Mock private FilterChain filterChain;

    private JwtRequestFilter jwtRequestFilter;

    @BeforeEach
    void setUp() {
        jwtRequestFilter =
                new JwtRequestFilter(userDetailsService, jwtUtil, refreshTokenServiceProvider);
        SecurityContextHolder.clearContext();
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void testValidTokenSetsAuthentication() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader("Authorization", "Bearer valid-token");
        MockHttpServletResponse response = new MockHttpServletResponse();

        MinilogUserDetails userDetails =
                new MinilogUserDetails(
                        1L,
                        "alice",
                        "encoded",
                        List.of(new MinilogGrantedAuthority(Role.ROLE_AUTHOR)));
        given(jwtUtil.getUsernameFromToken("valid-token")).willReturn("alice");
        given(jwtUtil.getTokenIdFromToken("valid-token")).willReturn("jti-1");
        given(refreshTokenServiceProvider.getIfAvailable()).willReturn(refreshTokenService);
        given(refreshTokenService.isAccessTokenRevoked("jti-1")).willReturn(false);
        given(userDetailsService.loadUserByUsername("alice")).willReturn(userDetails);
        given(jwtUtil.validateToken("valid-token", userDetails)).willReturn(true);

        jwtRequestFilter.doFilterInternal(request, response, filterChain);

        assertThat(SecurityContextHolder.getContext().getAuthentication()).isNotNull();
        assertThat(SecurityContextHolder.getContext().getAuthentication().getName())
                .isEqualTo("alice");
        verify(filterChain).doFilter(request, response);
    }

    @Test
    void testRevokedTokenLeavesUnauthenticated() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader("Authorization", "Bearer revoked-token");
        MockHttpServletResponse response = new MockHttpServletResponse();

        given(jwtUtil.getUsernameFromToken("revoked-token")).willReturn("alice");
        given(jwtUtil.getTokenIdFromToken("revoked-token")).willReturn("jti-revoked");
        given(refreshTokenServiceProvider.getIfAvailable()).willReturn(refreshTokenService);
        given(refreshTokenService.isAccessTokenRevoked("jti-revoked")).willReturn(true);

        jwtRequestFilter.doFilterInternal(request, response, filterChain);

        assertThat(SecurityContextHolder.getContext().getAuthentication()).isNull();
        verify(filterChain).doFilter(request, response);
    }

    @Test
    void testTamperedSignatureDoesNotThrowAndLeavesUnauthenticated() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader("Authorization", "Bearer tampered-token");
        MockHttpServletResponse response = new MockHttpServletResponse();
        given(jwtUtil.getUsernameFromToken("tampered-token"))
                .willThrow(new SignatureException("Invalid signature"));

        jwtRequestFilter.doFilterInternal(request, response, filterChain);

        assertThat(SecurityContextHolder.getContext().getAuthentication()).isNull();
        verify(filterChain).doFilter(request, response);
    }

    @Test
    void testMalformedTokenDoesNotThrowAndLeavesUnauthenticated() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader("Authorization", "Bearer malformed-token");
        MockHttpServletResponse response = new MockHttpServletResponse();
        given(jwtUtil.getUsernameFromToken("malformed-token"))
                .willThrow(new MalformedJwtException("Malformed"));

        jwtRequestFilter.doFilterInternal(request, response, filterChain);

        assertThat(SecurityContextHolder.getContext().getAuthentication()).isNull();
        verify(filterChain).doFilter(request, response);
    }

    @Test
    void testDeletedUserDoesNotThrowAndLeavesUnauthenticated() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader("Authorization", "Bearer orphan-token");
        MockHttpServletResponse response = new MockHttpServletResponse();
        given(jwtUtil.getUsernameFromToken("orphan-token")).willReturn("ghost");
        given(jwtUtil.getTokenIdFromToken("orphan-token")).willReturn("jti-orphan");
        given(refreshTokenServiceProvider.getIfAvailable()).willReturn(null);
        given(userDetailsService.loadUserByUsername("ghost"))
                .willThrow(new UsernameNotFoundException("Not found"));

        jwtRequestFilter.doFilterInternal(request, response, filterChain);

        assertThat(SecurityContextHolder.getContext().getAuthentication()).isNull();
        verify(filterChain).doFilter(request, response);
    }
}
