package com.asdf.minilog.security;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import java.io.Serializable;
import java.util.Base64;
import java.util.Date;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import javax.crypto.SecretKey;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.stereotype.Component;

/**
 * JWT 생성 및 검증 유틸리티 (jjwt 0.12.6 기준).
 *
 * <p>[기존 코드(jjwt 0.11.x 문법)가 깨진 이유]
 *
 * <ul>
 *   <li>build.gradle은 jjwt 0.12.6을 사용하지만, 기존 코드는 0.11.x API를 호출하여 컴파일 오류가 발생함.
 *   <li>0.12.0에서 {@code Jwts.parserBuilder()}, {@code setSigningKey()}, {@code parseClaimsJws()},
 *       {@code getBody()}가 제거/대체됨.
 *   <li>{@code io.jsonwebtoken.SignatureAlgorithm} enum은 deprecated되었고, {@code
 *       io.jsonwebtoken.security.SignatureAlgorithm}은 인터페이스라 {@code HS256.getJcaName()}이 존재하지 않음.
 * </ul>
 *
 * <p>[0.12.6 API로 수정해야 하는 이유]
 *
 * <ul>
 *   <li>{@code verifyWith(SecretKey)}로 대칭키 타입 안전성을 강제하고, {@code Keys.hmacShaKeyFor()}가 HS256 최소 키
 *       길이(256비트 = 32바이트)를 자동 검증함.
 *   <li>최신 보안 패치 및 Spring Boot 3.x / 로드맵 기준 버전을 유지하기 위함.
 * </ul>
 *
 * <p>[사용법]
 *
 * <ul>
 *   <li>설정: {@code application.properties}의 {@code jwt.secret}에 Base64 인코딩된 32바이트 이상 비밀키를 지정.
 *   <li>발급: {@code generateToken(userDetails, userId)}로 서명된 JWT 문자열 생성.
 *   <li>검증/조회: {@code validateToken(token, userDetails)}, {@code getUsernameFromToken(token)},
 *       {@code getUserIdFromToken(token)} 사용.
 * </ul>
 */
@Component
public class JwtUtil implements Serializable {
    private static final long serialVersionUID = -2550185165626007488L;
    // Access Token 만료 시간: 30분 (Refresh Token과 함께 사용해 탈취 시 피해 창 최소화)
    public static final long JWT_VALIDITY = 30 * 60;

    @Value("${jwt.secret}")
    private String secret;

    public String getUsernameFromToken(String token) {
        return getClaimFromToken(token, Claims::getSubject);
    }

    public String getTokenIdFromToken(String token) {
        return getClaimFromToken(token, Claims::getId);
    }

    public Long getUserIdFromToken(String token) {
        String jwt;
        if (token.startsWith("Bearer ")) {
            jwt = token.substring(7);
        } else {
            jwt = token;
        }
        return getClaimFromToken(jwt, claims -> claims.get("userId", Long.class));
    }

    public Date getExpirationDateFromToken(String token) {
        return getClaimFromToken(token, Claims::getExpiration);
    }

    public <T> T getClaimFromToken(String token, Function<Claims, T> claimsResolver) {
        Claims claims = getAllClaimsFromToken(token);
        return claimsResolver.apply(claims);
    }

    // jjwt 0.12.x에서는 verifyWith()가 Key 대신 SecretKey를 요구한다.
    // Keys.hmacShaKeyFor()는 Base64 디코딩된 바이트 배열 길이가 HS256 기준 최소 32바이트(256비트)인지 검증한다.
    private SecretKey getSigningKey() {
        return Keys.hmacShaKeyFor(Base64.getDecoder().decode(secret));
    }

    private Claims getAllClaimsFromToken(String token) {
        // jjwt 0.11.x:
        // Jwts.parserBuilder().setSigningKey(key).build().parseClaimsJws(token).getBody()
        // jjwt 0.12.x:
        // Jwts.parser().verifyWith(secretKey).build().parseSignedClaims(token).getPayload()
        return Jwts.parser()
                .verifyWith(getSigningKey())
                .build()
                .parseSignedClaims(token)
                .getPayload();
    }

    private Boolean isTokenExpired(String token) {
        Date expiration = getExpirationDateFromToken(token);
        return expiration.before(new Date());
    }

    public String generateToken(UserDetails userDetails, Long userId) {
        Map<String, Object> claims = new HashMap<>();
        claims.put("userId", userId);

        // jjwt 0.12.x에서는 setXxx() 대신 claims(), subject(), issuedAt(), expiration()을 사용하며,
        // 서명 알고리즘은 Jwts.SIG.HS256과 SecretKey(getSigningKey())를 전달한다.
        return Jwts.builder()
                .claims(claims)
                .id(UUID.randomUUID().toString())
                .subject(userDetails.getUsername())
                .issuedAt(new Date(System.currentTimeMillis()))
                .expiration(new Date(System.currentTimeMillis() + JWT_VALIDITY * 1000))
                .signWith(getSigningKey(), Jwts.SIG.HS256)
                .compact();
    }

    public Boolean validateToken(String token, UserDetails userDetails) {
        String username = getUsernameFromToken(token);
        return (username.equals(userDetails.getUsername()) && !isTokenExpired(token));
    }
}
