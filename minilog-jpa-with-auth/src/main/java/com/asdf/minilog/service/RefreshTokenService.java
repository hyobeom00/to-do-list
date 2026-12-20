package com.asdf.minilog.service;

import com.asdf.minilog.dto.AuthenticationResponseDto;
import com.asdf.minilog.entity.RefreshToken;
import com.asdf.minilog.entity.RevokedToken;
import com.asdf.minilog.entity.User;
import com.asdf.minilog.exception.UserNotFoundException;
import com.asdf.minilog.repository.RefreshTokenRepository;
import com.asdf.minilog.repository.RevokedTokenRepository;
import com.asdf.minilog.repository.UserRepository;
import com.asdf.minilog.security.JwtUtil;
import com.asdf.minilog.security.MinilogGrantedAuthority;
import com.asdf.minilog.security.MinilogUserDetails;
import io.jsonwebtoken.JwtException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Base64;
import java.util.Date;
import java.util.HexFormat;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Refresh Token 발급·회전(Rotation)·폐기 및 로그아웃된 Access Token({@code jti}) 블랙리스트를 관리하는 서비스. */
@Service
@Transactional
public class RefreshTokenService {

    public static final long REFRESH_TOKEN_VALIDITY_DAYS = 7L;
    private static final Logger logger = LoggerFactory.getLogger(RefreshTokenService.class);
    private static final SecureRandom SECURE_RANDOM = new SecureRandom();

    private final RefreshTokenRepository refreshTokenRepository;
    private final RevokedTokenRepository revokedTokenRepository;
    private final UserRepository userRepository;
    private final JwtUtil jwtUtil;

    public RefreshTokenService(
            RefreshTokenRepository refreshTokenRepository,
            RevokedTokenRepository revokedTokenRepository,
            UserRepository userRepository,
            JwtUtil jwtUtil) {
        this.refreshTokenRepository = refreshTokenRepository;
        this.revokedTokenRepository = revokedTokenRepository;
        this.userRepository = userRepository;
        this.jwtUtil = jwtUtil;
    }

    public String issueRefreshToken(Long userId) {
        User user =
                userRepository
                        .findById(userId)
                        .orElseThrow(
                                () ->
                                        new UserNotFoundException(
                                                String.format(
                                                        "해당 아이디(%d)를 가진 사용자를 찾을 수 없습니다.", userId)));
        return createAndSaveRefreshToken(user);
    }

    // Refresh Token Rotation: 기존 토큰을 폐기하고 새 Access Token + 새 Refresh Token 발급
    public AuthenticationResponseDto rotateRefreshToken(String rawRefreshToken) {
        String tokenHash = sha256Hex(rawRefreshToken);
        RefreshToken stored =
                refreshTokenRepository
                        .findByTokenHash(tokenHash)
                        .orElseThrow(() -> new IllegalArgumentException("유효하지 않은 리프레시 토큰입니다."));

        if (stored.isRevoked() || stored.getExpiresAt().isBefore(LocalDateTime.now())) {
            throw new IllegalArgumentException("만료되었거나 이미 폐기된 리프레시 토큰입니다.");
        }

        stored.setRevoked(true);
        refreshTokenRepository.save(stored);

        User user = stored.getUser();
        List<GrantedAuthority> authorities =
                user.getRoles().stream()
                        .map(MinilogGrantedAuthority::new)
                        .map(GrantedAuthority.class::cast)
                        .toList();
        MinilogUserDetails userDetails =
                new MinilogUserDetails(
                        user.getId(), user.getUsername(), user.getPassword(), authorities);

        String newAccessToken = jwtUtil.generateToken(userDetails, user.getId());
        String newRefreshToken = createAndSaveRefreshToken(user);

        return AuthenticationResponseDto.builder()
                .jwt(newAccessToken)
                .refreshToken(newRefreshToken)
                .build();
    }

    // 로그아웃 시 Refresh Token 폐기 + 현재 Access Token(jti)을 블랙리스트에 즉시 등록
    public void logout(String authorizationHeader, String rawRefreshToken) {
        if (rawRefreshToken != null && !rawRefreshToken.isBlank()) {
            refreshTokenRepository
                    .findByTokenHash(sha256Hex(rawRefreshToken))
                    .ifPresent(
                            token -> {
                                token.setRevoked(true);
                                refreshTokenRepository.save(token);
                            });
        }

        if (authorizationHeader != null && authorizationHeader.startsWith("Bearer ")) {
            String accessToken = authorizationHeader.substring(7);
            try {
                String tokenId = jwtUtil.getTokenIdFromToken(accessToken);
                Date expiration = jwtUtil.getExpirationDateFromToken(accessToken);
                if (tokenId != null && !revokedTokenRepository.existsByTokenId(tokenId)) {
                    LocalDateTime expiresAt =
                            LocalDateTime.ofInstant(expiration.toInstant(), ZoneId.systemDefault());
                    revokedTokenRepository.save(
                            RevokedToken.builder().tokenId(tokenId).expiresAt(expiresAt).build());
                }
            } catch (JwtException | IllegalArgumentException e) {
                logger.warn(
                        "Skipping blacklist for invalid/expired access token: {}", e.getMessage());
            }
        }
    }

    @Transactional(readOnly = true)
    public boolean isAccessTokenRevoked(String tokenId) {
        if (tokenId == null || tokenId.isBlank()) {
            return false;
        }
        return revokedTokenRepository.existsByTokenId(tokenId);
    }

    private String createAndSaveRefreshToken(User user) {
        byte[] randomBytes = new byte[32];
        SECURE_RANDOM.nextBytes(randomBytes);
        String rawToken = Base64.getUrlEncoder().withoutPadding().encodeToString(randomBytes);

        RefreshToken refreshToken =
                RefreshToken.builder()
                        .tokenHash(sha256Hex(rawToken))
                        .user(user)
                        .expiresAt(LocalDateTime.now().plusDays(REFRESH_TOKEN_VALIDITY_DAYS))
                        .revoked(false)
                        .build();
        refreshTokenRepository.save(refreshToken);
        return rawToken;
    }

    static String sha256Hex(String input) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(input.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hash);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 algorithm not available", e);
        }
    }
}
