package com.asdf.minilog.security.oauth2;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.given;

import com.asdf.minilog.entity.Role;
import com.asdf.minilog.security.JwtUtil;
import com.asdf.minilog.security.MinilogGrantedAuthority;
import com.asdf.minilog.security.MinilogUserDetails;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;

// OAuth2 로그인 성공 시 JWT가 JSON({"jwt": "..."}) 형태로 응답되는지 검증하는 단위 테스트
@ExtendWith(MockitoExtension.class)
class OAuth2AuthenticationSuccessHandlerTests {

    @Mock private JwtUtil jwtUtil;

    @Test
    void testOnAuthenticationSuccessWritesJwtJson() throws Exception {
        ObjectMapper objectMapper = new ObjectMapper();
        OAuth2AuthenticationSuccessHandler handler =
                new OAuth2AuthenticationSuccessHandler(jwtUtil, objectMapper);

        MinilogUserDetails principal =
                new MinilogUserDetails(
                        7L,
                        "naver_abc",
                        "encoded",
                        List.of(new MinilogGrantedAuthority(Role.ROLE_AUTHOR)));
        given(jwtUtil.generateToken(principal, 7L)).willReturn("mock-jwt-token");

        MockHttpServletRequest request = new MockHttpServletRequest();
        MockHttpServletResponse response = new MockHttpServletResponse();
        UsernamePasswordAuthenticationToken auth =
                new UsernamePasswordAuthenticationToken(
                        principal, null, principal.getAuthorities());

        handler.onAuthenticationSuccess(request, response, auth);

        assertThat(response.getStatus()).isEqualTo(200);
        assertThat(response.getContentType()).startsWith("application/json");
        assertThat(response.getContentAsString()).isEqualTo("{\"jwt\":\"mock-jwt-token\"}");
    }
}
