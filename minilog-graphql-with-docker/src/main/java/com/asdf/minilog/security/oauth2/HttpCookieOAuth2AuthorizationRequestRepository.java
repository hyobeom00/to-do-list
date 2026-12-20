package com.asdf.minilog.security.oauth2;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.util.Base64;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseCookie;
import org.springframework.security.oauth2.client.web.AuthorizationRequestRepository;
import org.springframework.security.oauth2.core.endpoint.OAuth2AuthorizationRequest;
import org.springframework.stereotype.Component;

/**
 * OAuth2 인가 요청({@code state}, {@code redirect_uri} 등)을 서버 HttpSession 대신 HMAC-SHA256 서명된 HttpOnly
 * 쿠키에 임시 저장하는 저장소.
 *
 * <p>이를 통해 OAuth2 로그인을 지원하면서도 {@code SessionCreationPolicy.STATELESS}를 유지할 수 있으며, Java 기본 직렬화 대신
 * JSON + HMAC 서명을 사용해 역직렬화 및 쿠키 변조 위험을 차단한다.
 */
@Component
public class HttpCookieOAuth2AuthorizationRequestRepository
        implements AuthorizationRequestRepository<OAuth2AuthorizationRequest> {

    public static final String OAUTH2_AUTHORIZATION_REQUEST_COOKIE_NAME = "oauth2_auth_request";
    private static final int COOKIE_EXPIRE_SECONDS = 180;
    private static final String HMAC_ALGORITHM = "HmacSHA256";
    private static final Logger logger =
            LoggerFactory.getLogger(HttpCookieOAuth2AuthorizationRequestRepository.class);

    private final ObjectMapper objectMapper;
    private final byte[] signingKeyBytes;

    public HttpCookieOAuth2AuthorizationRequestRepository(
            ObjectMapper objectMapper, @Value("${jwt.secret}") String secret) {
        this.objectMapper = objectMapper;
        this.signingKeyBytes = Base64.getDecoder().decode(secret);
    }

    @Override
    public OAuth2AuthorizationRequest loadAuthorizationRequest(HttpServletRequest request) {
        Cookie cookie = findCookie(request, OAUTH2_AUTHORIZATION_REQUEST_COOKIE_NAME);
        if (cookie == null || cookie.getValue() == null || cookie.getValue().isBlank()) {
            return null;
        }
        return deserialize(cookie.getValue());
    }

    @Override
    public void saveAuthorizationRequest(
            OAuth2AuthorizationRequest authorizationRequest,
            HttpServletRequest request,
            HttpServletResponse response) {
        if (authorizationRequest == null) {
            deleteCookie(request, response);
            return;
        }
        String value = serialize(authorizationRequest);
        ResponseCookie cookie =
                ResponseCookie.from(OAUTH2_AUTHORIZATION_REQUEST_COOKIE_NAME, value)
                        .httpOnly(true)
                        .secure(request.isSecure())
                        .path("/")
                        .sameSite("Lax")
                        .maxAge(COOKIE_EXPIRE_SECONDS)
                        .build();
        response.addHeader(HttpHeaders.SET_COOKIE, cookie.toString());
    }

    @Override
    public OAuth2AuthorizationRequest removeAuthorizationRequest(
            HttpServletRequest request, HttpServletResponse response) {
        OAuth2AuthorizationRequest authorizationRequest = loadAuthorizationRequest(request);
        deleteCookie(request, response);
        return authorizationRequest;
    }

    private void deleteCookie(HttpServletRequest request, HttpServletResponse response) {
        ResponseCookie expiredCookie =
                ResponseCookie.from(OAUTH2_AUTHORIZATION_REQUEST_COOKIE_NAME, "")
                        .httpOnly(true)
                        .secure(request.isSecure())
                        .path("/")
                        .sameSite("Lax")
                        .maxAge(0)
                        .build();
        response.addHeader(HttpHeaders.SET_COOKIE, expiredCookie.toString());
    }

    private Cookie findCookie(HttpServletRequest request, String name) {
        Cookie[] cookies = request.getCookies();
        if (cookies == null) {
            return null;
        }
        for (Cookie cookie : cookies) {
            if (name.equals(cookie.getName())) {
                return cookie;
            }
        }
        return null;
    }

    private String serialize(OAuth2AuthorizationRequest authRequest) {
        try {
            Map<String, Object> payloadMap = new HashMap<>();
            payloadMap.put("authorizationUri", authRequest.getAuthorizationUri());
            payloadMap.put("clientId", authRequest.getClientId());
            payloadMap.put("redirectUri", authRequest.getRedirectUri());
            payloadMap.put("scopes", authRequest.getScopes());
            payloadMap.put("state", authRequest.getState());
            payloadMap.put("additionalParameters", authRequest.getAdditionalParameters());
            payloadMap.put("authorizationRequestUri", authRequest.getAuthorizationRequestUri());
            payloadMap.put("attributes", authRequest.getAttributes());

            byte[] jsonBytes = objectMapper.writeValueAsBytes(payloadMap);
            String encodedPayload =
                    Base64.getUrlEncoder().withoutPadding().encodeToString(jsonBytes);
            String signature = sign(encodedPayload);
            return encodedPayload + "." + signature;
        } catch (Exception e) {
            throw new IllegalStateException("OAuth2 인가 요청 직렬화에 실패했습니다.", e);
        }
    }

    @SuppressWarnings("unchecked")
    private OAuth2AuthorizationRequest deserialize(String cookieValue) {
        try {
            int dotIndex = cookieValue.indexOf('.');
            if (dotIndex <= 0 || dotIndex >= cookieValue.length() - 1) {
                return null;
            }
            String encodedPayload = cookieValue.substring(0, dotIndex);
            String providedSignature = cookieValue.substring(dotIndex + 1);
            String expectedSignature = sign(encodedPayload);

            if (!MessageDigest.isEqual(
                    providedSignature.getBytes(StandardCharsets.UTF_8),
                    expectedSignature.getBytes(StandardCharsets.UTF_8))) {
                logger.warn("OAuth2 authorization request cookie signature mismatch");
                return null;
            }

            byte[] jsonBytes = Base64.getUrlDecoder().decode(encodedPayload);
            Map<String, Object> payloadMap =
                    objectMapper.readValue(jsonBytes, new TypeReference<>() {});

            Set<String> scopes =
                    payloadMap.get("scopes") instanceof List<?> scopeList
                            ? new LinkedHashSet<>(scopeList.stream().map(Object::toString).toList())
                            : Collections.emptySet();
            Map<String, Object> additionalParameters =
                    payloadMap.get("additionalParameters") instanceof Map<?, ?> map
                            ? (Map<String, Object>) map
                            : Collections.emptyMap();
            Map<String, Object> attributes =
                    payloadMap.get("attributes") instanceof Map<?, ?> map
                            ? (Map<String, Object>) map
                            : Collections.emptyMap();

            return OAuth2AuthorizationRequest.authorizationCode()
                    .authorizationUri((String) payloadMap.get("authorizationUri"))
                    .clientId((String) payloadMap.get("clientId"))
                    .redirectUri((String) payloadMap.get("redirectUri"))
                    .scopes(scopes)
                    .state((String) payloadMap.get("state"))
                    .additionalParameters(additionalParameters)
                    .authorizationRequestUri((String) payloadMap.get("authorizationRequestUri"))
                    .attributes(attributes)
                    .build();
        } catch (Exception e) {
            logger.warn(
                    "Failed to deserialize OAuth2 authorization request cookie: {}",
                    e.getMessage());
            return null;
        }
    }

    private String sign(String payload) throws GeneralSecurityException {
        Mac mac = Mac.getInstance(HMAC_ALGORITHM);
        mac.init(new SecretKeySpec(signingKeyBytes, HMAC_ALGORITHM));
        byte[] sigBytes = mac.doFinal(payload.getBytes(StandardCharsets.UTF_8));
        return Base64.getUrlEncoder().withoutPadding().encodeToString(sigBytes);
    }
}
