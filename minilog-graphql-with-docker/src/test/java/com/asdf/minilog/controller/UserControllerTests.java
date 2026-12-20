package com.asdf.minilog.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.willDoNothing;
import static org.mockito.BDDMockito.willThrow;
import static org.mockito.Mockito.verify;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.asdf.minilog.config.SecurityConfig;
import com.asdf.minilog.dto.UserRequestDto;
import com.asdf.minilog.dto.UserResponseDto;
import com.asdf.minilog.entity.Role;
import com.asdf.minilog.exception.NotAuthorizedException;
import com.asdf.minilog.exception.UserNotFoundException;
import com.asdf.minilog.security.JwtAuthenticationEntryPoint;
import com.asdf.minilog.security.JwtUtil;
import com.asdf.minilog.security.MinilogGrantedAuthority;
import com.asdf.minilog.security.MinilogUserDetails;
import com.asdf.minilog.service.UserService;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.data.jpa.mapping.JpaMetamodelMappingContext;
import org.springframework.http.MediaType;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.test.web.servlet.MockMvc;

// UserController의 웹 계층(v2 경로, SecurityConfig 인가, @AuthenticationPrincipal, 예외 응답) 슬라이스 테스트
// SecurityConfig와 JwtAuthenticationEntryPoint를 함께 import하여 실제 보안 필터·권한 규칙을 검증
@WebMvcTest(UserController.class)
@Import({SecurityConfig.class, JwtAuthenticationEntryPoint.class})
@MockBean(JpaMetamodelMappingContext.class)
class UserControllerTests {

    @Autowired private MockMvc mockMvc; // HTTP 요청/응답 시뮬레이션 도구
    @Autowired private ObjectMapper objectMapper; // DTO <-> JSON 변환기
    @MockBean private UserService userService; // 실제 DB 대신 가짜(Mock) 서비스 주입
    @MockBean private JwtUtil jwtUtil; // JwtRequestFilter 의존성 모킹
    @MockBean private UserDetailsService userDetailsService; // JwtRequestFilter 의존성 모킹

    // 일반 작성자(ROLE_AUTHOR) 테스트용 인증 주체
    private MinilogUserDetails authorUser(Long id, String username) {
        return new MinilogUserDetails(
                id, username, "pw", List.of(new MinilogGrantedAuthority(Role.ROLE_AUTHOR)));
    }

    // 관리자(ROLE_ADMIN) 테스트용 인증 주체
    private MinilogUserDetails adminUser() {
        return new MinilogUserDetails(
                100L, "admin", "pw", List.of(new MinilogGrantedAuthority(Role.ROLE_ADMIN)));
    }

    // GET /api/v2/user -> 미인증 요청 시 JwtAuthenticationEntryPoint가 401 Unauthorized 반환 검증
    @Test
    void testGetUsersUnauthorized() throws Exception {
        mockMvc.perform(get("/api/v2/user")).andExpect(status().isUnauthorized());
    }

    // GET /api/v2/user -> ADMIN 권한으로 전체 사용자 목록 조회 시 200 OK와 JSON 배열 반환 검증
    @Test
    void testGetUsers() throws Exception {
        List<UserResponseDto> users =
                List.of(
                        UserResponseDto.builder().id(1L).username("alice").build(),
                        UserResponseDto.builder().id(2L).username("bob").build());
        given(userService.getUsers()).willReturn(users);

        mockMvc.perform(get("/api/v2/user").with(user(adminUser())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].id").value(1L))
                .andExpect(jsonPath("$[0].username").value("alice"))
                .andExpect(jsonPath("$[1].username").value("bob"));
    }

    // GET /api/v2/user -> 일반 사용자(ROLE_AUTHOR)가 전체 사용자 목록 조회 시 403 Forbidden 반환 검증
    @Test
    void testGetUsersAsAuthorReturnsForbidden() throws Exception {
        mockMvc.perform(get("/api/v2/user").with(user(authorUser(1L, "alice"))))
                .andExpect(status().isForbidden());
    }

    // GET /api/v2/user/{userId} -> 존재하는 사용자 조회 시 200 OK와 사용자 정보 반환 검증
    @Test
    void testGetUserByIdFound() throws Exception {
        UserResponseDto userDto = UserResponseDto.builder().id(1L).username("alice").build();
        given(userService.getUserById(1L)).willReturn(Optional.of(userDto));

        mockMvc.perform(get("/api/v2/user/1").with(user(authorUser(1L, "alice"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(1L))
                .andExpect(jsonPath("$.username").value("alice"));
    }

    // GET /api/v2/user/{userId} -> 존재하지 않는 사용자 조회 시 404 Not Found 반환 검증
    @Test
    void testGetUserByIdNotFound() throws Exception {
        given(userService.getUserById(99L)).willReturn(Optional.empty());

        mockMvc.perform(get("/api/v2/user/99").with(user(authorUser(1L, "alice"))))
                .andExpect(status().isNotFound());
    }

    // POST /api/v2/user -> 회원가입은 미인증 상태에서도 허용되며 성공 시 200 OK 반환 검증
    @Test
    void testCreateUser() throws Exception {
        UserRequestDto request =
                UserRequestDto.builder().username("alice").password("secret").build();
        UserResponseDto response = UserResponseDto.builder().id(1L).username("alice").build();
        given(userService.createUser(any(UserRequestDto.class))).willReturn(response);

        mockMvc.perform(
                        post("/api/v2/user")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(1L))
                .andExpect(jsonPath("$.username").value("alice"));
    }

    // POST /api/v2/user -> 중복 사용자명으로 IllegalArgumentException 발생 시 400 Bad Request 반환 검증
    @Test
    void testCreateUserDuplicateUsernameReturnsBadRequest() throws Exception {
        UserRequestDto request =
                UserRequestDto.builder().username("alice").password("secret").build();
        given(userService.createUser(any(UserRequestDto.class)))
                .willThrow(new IllegalArgumentException("이미 존재하는 사용자 이름입니다."));

        mockMvc.perform(
                        post("/api/v2/user")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isBadRequest())
                .andExpect(content().string("이미 존재하는 사용자 이름입니다."));
    }

    // PUT /api/v2/user/{userId} -> 인증된 본인 정보 수정 성공 시 200 OK와 수정된 정보 반환 검증
    // (v2 인증 도입: updateUser(MinilogUserDetails, Long, UserRequestDto) 시그니처 반영)
    @Test
    void testUpdateUser() throws Exception {
        UserRequestDto request =
                UserRequestDto.builder().username("alice-updated").password("new-secret").build();
        UserResponseDto response =
                UserResponseDto.builder().id(1L).username("alice-updated").build();
        given(
                        userService.updateUser(
                                any(MinilogUserDetails.class), eq(1L), any(UserRequestDto.class)))
                .willReturn(response);

        mockMvc.perform(
                        put("/api/v2/user/1")
                                .with(user(authorUser(1L, "alice")))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(1L))
                .andExpect(jsonPath("$.username").value("alice-updated"));
    }

    // PUT /api/v2/user/{userId} -> 권한 없는 사용자가 수정 시 NotAuthorizedException -> 403 Forbidden 반환 검증
    @Test
    void testUpdateUserNotAuthorizedReturnsForbidden() throws Exception {
        UserRequestDto request =
                UserRequestDto.builder().username("hacked").password("new-secret").build();
        given(
                        userService.updateUser(
                                any(MinilogUserDetails.class), eq(1L), any(UserRequestDto.class)))
                .willThrow(new NotAuthorizedException("권한이 없습니다."));

        mockMvc.perform(
                        put("/api/v2/user/1")
                                .with(user(authorUser(2L, "bob")))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isForbidden());
    }

    // PUT /api/v2/user/{userId} -> 수정 대상 사용자가 없을 때 404 Not Found 반환 검증
    @Test
    void testUpdateUserNotFound() throws Exception {
        UserRequestDto request =
                UserRequestDto.builder().username("alice-updated").password("new-secret").build();
        given(
                        userService.updateUser(
                                any(MinilogUserDetails.class), eq(99L), any(UserRequestDto.class)))
                .willThrow(new UserNotFoundException("해당 아이디(99)를 가진 사용자를 찾을 수 없습니다."));

        mockMvc.perform(
                        put("/api/v2/user/99")
                                .with(user(adminUser()))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isNotFound());
    }

    // DELETE /api/v2/user/{userId} -> ADMIN 권한으로 사용자 삭제 시 204 No Content 반환 검증
    @Test
    void testDeleteUserAsAdmin() throws Exception {
        willDoNothing().given(userService).deleteUser(1L);

        mockMvc.perform(delete("/api/v2/user/1").with(user(adminUser())))
                .andExpect(status().isNoContent());
        verify(userService).deleteUser(1L);
    }

    // DELETE /api/v2/user/{userId} -> 일반 사용자(ROLE_AUTHOR)가 삭제 시도 시 403 Forbidden 반환 검증
    @Test
    void testDeleteUserAsAuthorReturnsForbidden() throws Exception {
        mockMvc.perform(delete("/api/v2/user/1").with(user(authorUser(1L, "alice"))))
                .andExpect(status().isForbidden());
    }

    // DELETE /api/v2/user/{userId} -> ADMIN 권한으로 없는 사용자 삭제 시 404 Not Found 반환 검증
    @Test
    void testDeleteUserNotFound() throws Exception {
        willThrow(new UserNotFoundException("해당 아이디(99)를 가진 사용자를 찾을 수 없습니다."))
                .given(userService)
                .deleteUser(99L);

        mockMvc.perform(delete("/api/v2/user/99").with(user(adminUser())))
                .andExpect(status().isNotFound());
    }
}
