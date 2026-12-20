package com.asdf.minilog.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verify;

import com.asdf.minilog.dto.AuthenticationResponseDto;
import com.asdf.minilog.entity.RefreshToken;
import com.asdf.minilog.entity.RevokedToken;
import com.asdf.minilog.entity.Role;
import com.asdf.minilog.entity.User;
import com.asdf.minilog.repository.RefreshTokenRepository;
import com.asdf.minilog.repository.RevokedTokenRepository;
import com.asdf.minilog.repository.UserRepository;
import com.asdf.minilog.security.JwtUtil;
import java.time.LocalDateTime;
import java.util.Date;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class RefreshTokenServiceTests {

    @Mock private RefreshTokenRepository refreshTokenRepository;
    @Mock private RevokedTokenRepository revokedTokenRepository;
    @Mock private UserRepository userRepository;
    @Mock private JwtUtil jwtUtil;
    @InjectMocks private RefreshTokenService refreshTokenService;

    @Test
    void testIssueRefreshTokenStoresSha256Hash() {
        User user =
                User.builder()
                        .id(1L)
                        .username("alice")
                        .password("encoded")
                        .roles(Set.of(Role.ROLE_AUTHOR))
                        .build();
        given(userRepository.findById(1L)).willReturn(Optional.of(user));

        String rawToken = refreshTokenService.issueRefreshToken(1L);

        assertThat(rawToken).isNotBlank();
        ArgumentCaptor<RefreshToken> captor = ArgumentCaptor.forClass(RefreshToken.class);
        verify(refreshTokenRepository).save(captor.capture());
        assertThat(captor.getValue().getTokenHash())
                .isEqualTo(RefreshTokenService.sha256Hex(rawToken));
        assertThat(captor.getValue().getTokenHash()).isNotEqualTo(rawToken);
        assertThat(captor.getValue().isRevoked()).isFalse();
    }

    @Test
    void testRotateRefreshTokenRevokesOldAndIssuesNewPair() {
        User user =
                User.builder()
                        .id(1L)
                        .username("alice")
                        .password("encoded")
                        .roles(Set.of(Role.ROLE_AUTHOR))
                        .build();
        String rawOldToken = "old-raw-refresh-token";
        RefreshToken stored =
                RefreshToken.builder()
                        .id(10L)
                        .tokenHash(RefreshTokenService.sha256Hex(rawOldToken))
                        .user(user)
                        .expiresAt(LocalDateTime.now().plusDays(3))
                        .revoked(false)
                        .build();
        given(refreshTokenRepository.findByTokenHash(RefreshTokenService.sha256Hex(rawOldToken)))
                .willReturn(Optional.of(stored));
        given(jwtUtil.generateToken(any(), any())).willReturn("new-access-jwt");

        AuthenticationResponseDto result = refreshTokenService.rotateRefreshToken(rawOldToken);

        assertThat(stored.isRevoked()).isTrue();
        assertThat(result.getJwt()).isEqualTo("new-access-jwt");
        assertThat(result.getRefreshToken()).isNotBlank().isNotEqualTo(rawOldToken);
    }

    @Test
    void testRotateRevokedRefreshTokenThrowsException() {
        String rawOldToken = "revoked-token";
        RefreshToken stored =
                RefreshToken.builder()
                        .id(10L)
                        .tokenHash(RefreshTokenService.sha256Hex(rawOldToken))
                        .expiresAt(LocalDateTime.now().plusDays(3))
                        .revoked(true)
                        .build();
        given(refreshTokenRepository.findByTokenHash(RefreshTokenService.sha256Hex(rawOldToken)))
                .willReturn(Optional.of(stored));

        assertThatThrownBy(() -> refreshTokenService.rotateRefreshToken(rawOldToken))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("만료되었거나 이미 폐기된");
    }

    @Test
    void testLogoutRevokesRefreshTokenAndBlacklistsAccessTokenJti() {
        String rawRefresh = "active-refresh-token";
        RefreshToken stored =
                RefreshToken.builder()
                        .id(10L)
                        .tokenHash(RefreshTokenService.sha256Hex(rawRefresh))
                        .expiresAt(LocalDateTime.now().plusDays(3))
                        .revoked(false)
                        .build();
        given(refreshTokenRepository.findByTokenHash(RefreshTokenService.sha256Hex(rawRefresh)))
                .willReturn(Optional.of(stored));
        given(jwtUtil.getTokenIdFromToken("access-jwt")).willReturn("jti-123");
        given(jwtUtil.getExpirationDateFromToken("access-jwt"))
                .willReturn(new Date(System.currentTimeMillis() + 60_000));
        given(revokedTokenRepository.existsByTokenId("jti-123")).willReturn(false);

        refreshTokenService.logout("Bearer access-jwt", rawRefresh);

        assertThat(stored.isRevoked()).isTrue();
        ArgumentCaptor<RevokedToken> captor = ArgumentCaptor.forClass(RevokedToken.class);
        verify(revokedTokenRepository).save(captor.capture());
        assertThat(captor.getValue().getTokenId()).isEqualTo("jti-123");
    }
}
