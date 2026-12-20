package com.asdf.minilog.security.oauth2;

import com.asdf.minilog.dto.AuthenticationResponseDto;
import com.asdf.minilog.security.JwtUtil;
import com.asdf.minilog.security.MinilogUserDetails;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import org.springframework.http.MediaType;
import org.springframework.security.core.Authentication;
import org.springframework.security.web.authentication.AuthenticationSuccessHandler;
import org.springframework.stereotype.Component;

/**
 * OAuth2 소셜 로그인 성공 시 Minilog 자체 JWT를 발급하여 JSON({@code {"jwt": "..."}})으로 즉시 반환하는 핸들러.
 *
 * <p>현재는 프론트엔드 없이 백엔드·Swagger 단독으로 검증하는 단계이므로, 브라우저에서 {@code
 * /oauth2/authorization/{google|kakao|naver}} 로그인 완료 후 출력되는 JWT를 복사해 Swagger UI의 Authorize에 바로 입력해
 * 테스트할 수 있도록 JSON 응답 방식을 사용한다.
 *
 * <p>추후 프론트엔드 연동 시에는 {@code response.sendRedirect(...)} 또는 HttpOnly 쿠키 전달 방식으로 확장한다.
 */
@Component
public class OAuth2AuthenticationSuccessHandler implements AuthenticationSuccessHandler {
    private final JwtUtil jwtUtil;
    private final ObjectMapper objectMapper;

    public OAuth2AuthenticationSuccessHandler(JwtUtil jwtUtil, ObjectMapper objectMapper) {
        this.jwtUtil = jwtUtil;
        this.objectMapper = objectMapper;
    }

    @Override
    public void onAuthenticationSuccess(
            HttpServletRequest request, HttpServletResponse response, Authentication authentication)
            throws IOException, ServletException {
        Object principal = authentication.getPrincipal();
        if (!(principal instanceof MinilogUserDetails userDetails)) {
            throw new IllegalStateException(
                    "Unsupported OAuth2 principal type: "
                            + (principal == null ? "null" : principal.getClass().getName()));
        }
        String jwt = jwtUtil.generateToken(userDetails, userDetails.getId());

        AuthenticationResponseDto body = AuthenticationResponseDto.builder().jwt(jwt).build();

        response.setStatus(HttpServletResponse.SC_OK);
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.getWriter().write(objectMapper.writeValueAsString(body));
    }
}
