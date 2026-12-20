package com.asdf.minilog.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verify;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.asdf.minilog.config.SecurityConfig;
import com.asdf.minilog.dto.AuthenticationResponseDto;
import com.asdf.minilog.entity.Role;
import com.asdf.minilog.security.JwtAuthenticationEntryPoint;
import com.asdf.minilog.security.JwtRequestFilter;
import com.asdf.minilog.security.JwtUtil;
import com.asdf.minilog.security.MinilogGrantedAuthority;
import com.asdf.minilog.security.MinilogUserDetails;
import com.asdf.minilog.service.RefreshTokenService;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.data.jpa.mapping.JpaMetamodelMappingContext;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(AuthenticationController.class)
@Import({SecurityConfig.class, JwtAuthenticationEntryPoint.class, JwtRequestFilter.class})
@MockBean(JpaMetamodelMappingContext.class)
class AuthenticationControllerTests {

    @Autowired private MockMvc mockMvc;

    @MockBean private AuthenticationManager authenticationManager;
    @MockBean private JwtUtil jwtUtil;
    @MockBean private RefreshTokenService refreshTokenService;
    @MockBean private UserDetailsService userDetailsService;

    @Test
    void testLoginSuccessReturnsJwtAndRefreshToken() throws Exception {
        MinilogUserDetails userDetails =
                new MinilogUserDetails(
                        1L,
                        "alice",
                        "encoded",
                        List.of(new MinilogGrantedAuthority(Role.ROLE_AUTHOR)));
        UsernamePasswordAuthenticationToken auth =
                new UsernamePasswordAuthenticationToken(
                        userDetails, null, userDetails.getAuthorities());

        given(authenticationManager.authenticate(any())).willReturn(auth);
        given(jwtUtil.generateToken(userDetails, 1L)).willReturn("mock-jwt");
        given(refreshTokenService.issueRefreshToken(1L)).willReturn("mock-refresh-token");

        mockMvc.perform(
                        post("/api/v2/auth/login")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"username\":\"alice\",\"password\":\"pw123\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.jwt").value("mock-jwt"))
                .andExpect(jsonPath("$.refreshToken").value("mock-refresh-token"));
    }

    @Test
    void testLoginInvalidCredentialsReturnsUnauthorized() throws Exception {
        given(authenticationManager.authenticate(any()))
                .willThrow(new BadCredentialsException("Bad credentials"));

        mockMvc.perform(
                        post("/api/v2/auth/login")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"username\":\"alice\",\"password\":\"wrong\"}"))
                .andExpect(status().isUnauthorized())
                .andExpect(content().string("Invalid credentials"));
    }

    @Test
    void testLoginBlankInputReturnsBadRequest() throws Exception {
        mockMvc.perform(
                        post("/api/v2/auth/login")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"username\":\"\",\"password\":\"\"}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void testRefreshTokenSuccessReturnsNewTokens() throws Exception {
        given(refreshTokenService.rotateRefreshToken("old-refresh"))
                .willReturn(
                        AuthenticationResponseDto.builder()
                                .jwt("new-jwt")
                                .refreshToken("new-refresh")
                                .build());

        mockMvc.perform(
                        post("/api/v2/auth/refresh")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"refreshToken\":\"old-refresh\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.jwt").value("new-jwt"))
                .andExpect(jsonPath("$.refreshToken").value("new-refresh"));
    }

    @Test
    void testRefreshTokenInvalidReturnsUnauthorized() throws Exception {
        given(refreshTokenService.rotateRefreshToken("bad-refresh"))
                .willThrow(new IllegalArgumentException("유효하지 않은 리프레시 토큰입니다."));

        mockMvc.perform(
                        post("/api/v2/auth/refresh")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"refreshToken\":\"bad-refresh\"}"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void testLogoutRevokesTokensAndReturnsNoContent() throws Exception {
        MinilogUserDetails userDetails =
                new MinilogUserDetails(
                        1L,
                        "alice",
                        "encoded",
                        List.of(new MinilogGrantedAuthority(Role.ROLE_AUTHOR)));

        mockMvc.perform(
                        post("/api/v2/auth/logout")
                                .with(user(userDetails))
                                .header(HttpHeaders.AUTHORIZATION, "Bearer mock-jwt")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"refreshToken\":\"active-refresh\"}"))
                .andExpect(status().isNoContent());

        verify(refreshTokenService).logout("Bearer mock-jwt", "active-refresh");
    }
}
