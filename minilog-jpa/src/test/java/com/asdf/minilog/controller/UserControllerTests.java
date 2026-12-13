package com.asdf.minilog.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.willDoNothing;
import static org.mockito.BDDMockito.willThrow;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.asdf.minilog.dto.UserRequestDto;
import com.asdf.minilog.dto.UserResponseDto;
import com.asdf.minilog.exception.UserNotFoundException;
import com.asdf.minilog.service.UserService;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.data.jpa.mapping.JpaMetamodelMappingContext;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

// UserController의 웹 계층(요청 매핑, 직렬화, 상태 코드, 예외 응답)만 슬라이스 테스트
// @MockBean(JpaMetamodelMappingContext.class): MinilogApplication의 @EnableJpaAuditing으로 인한 JPA 메타모델
// 의존성을 웹 테스트에서 모킹
@WebMvcTest(UserController.class)
@MockBean(JpaMetamodelMappingContext.class)
class UserControllerTests {

    @Autowired private MockMvc mockMvc; // HTTP 요청/응답 시뮬레이션 도구
    @Autowired private ObjectMapper objectMapper; // DTO <-> JSON 변환기
    @MockBean private UserService userService; // 실제 DB 대신 가짜(Mock) 서비스 주입

    // GET /api/v1/user -> 전체 사용자 목록 조회 시 200 OK와 JSON 배열 반환 검증
    @Test
    void testGetUsers() throws Exception {
        List<UserResponseDto> users =
                List.of(
                        UserResponseDto.builder().id(1L).username("alice").build(),
                        UserResponseDto.builder().id(2L).username("bob").build());
        given(userService.getUsers()).willReturn(users);

        mockMvc.perform(get("/api/v1/user"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].id").value(1L))
                .andExpect(jsonPath("$[0].username").value("alice"))
                .andExpect(jsonPath("$[1].username").value("bob"));
    }

    // GET /api/v1/user/{userId} -> 존재하는 사용자 조회 시 200 OK와 사용자 정보 반환 검증
    @Test
    void testGetUserByIdFound() throws Exception {
        UserResponseDto user = UserResponseDto.builder().id(1L).username("alice").build();
        given(userService.getUserById(1L)).willReturn(Optional.of(user));

        mockMvc.perform(get("/api/v1/user/1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(1L))
                .andExpect(jsonPath("$.username").value("alice"));
    }

    // GET /api/v1/user/{userId} -> 존재하지 않는 사용자 조회 시 404 Not Found 반환 검증
    @Test
    void testGetUserByIdNotFound() throws Exception {
        given(userService.getUserById(99L)).willReturn(Optional.empty());

        mockMvc.perform(get("/api/v1/user/99")).andExpect(status().isNotFound());
    }

    // POST /api/v1/user -> 사용자 생성 성공 시 200 OK와 생성된 사용자 정보 반환 검증
    @Test
    void testCreateUser() throws Exception {
        UserRequestDto request =
                UserRequestDto.builder().username("alice").password("secret").build();
        UserResponseDto response = UserResponseDto.builder().id(1L).username("alice").build();
        given(userService.createUser(any(UserRequestDto.class))).willReturn(response);

        mockMvc.perform(
                        post("/api/v1/user")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(1L))
                .andExpect(jsonPath("$.username").value("alice"));
    }

    // POST /api/v1/user -> 중복 사용자명으로 IllegalArgumentException 발생 시 GlobalExceptionHandler가 400 Bad
    // Request 반환하는지 검증
    @Test
    void testCreateUserDuplicateUsernameReturnsBadRequest() throws Exception {
        UserRequestDto request =
                UserRequestDto.builder().username("alice").password("secret").build();
        given(userService.createUser(any(UserRequestDto.class)))
                .willThrow(new IllegalArgumentException("이미 존재하는 사용자 이름입니다."));

        mockMvc.perform(
                        post("/api/v1/user")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isBadRequest())
                .andExpect(content().string("이미 존재하는 사용자 이름입니다."));
    }

    // PUT /api/v1/user/{userId} -> 사용자 정보 수정 성공 시 200 OK와 수정된 정보 반환 검증
    @Test
    void testUpdateUser() throws Exception {
        UserRequestDto request =
                UserRequestDto.builder().username("alice-updated").password("new-secret").build();
        UserResponseDto response =
                UserResponseDto.builder().id(1L).username("alice-updated").build();
        given(userService.updateUser(eq(1L), any(UserRequestDto.class))).willReturn(response);

        mockMvc.perform(
                        put("/api/v1/user/1")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(1L))
                .andExpect(jsonPath("$.username").value("alice-updated"));
    }

    // PUT /api/v1/user/{userId} -> 수정 대상 사용자가 없을 때 GlobalExceptionHandler가 404 Not Found 반환하는지 검증
    @Test
    void testUpdateUserNotFound() throws Exception {
        UserRequestDto request =
                UserRequestDto.builder().username("alice-updated").password("new-secret").build();
        given(userService.updateUser(eq(99L), any(UserRequestDto.class)))
                .willThrow(new UserNotFoundException("해당 아이디(99)를 가진 사용자를 찾을 수 없습니다."));

        mockMvc.perform(
                        put("/api/v1/user/99")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isNotFound());
    }

    // DELETE /api/v1/user/{userId} -> 사용자 삭제 성공 시 204 No Content 반환 및 서비스 호출 여부 검증
    @Test
    void testDeleteUser() throws Exception {
        willDoNothing().given(userService).deleteUser(1L);

        mockMvc.perform(delete("/api/v1/user/1")).andExpect(status().isNoContent());
        verify(userService).deleteUser(1L);
    }

    // DELETE /api/v1/user/{userId} -> 삭제 대상 사용자가 없을 때 404 Not Found 반환 검증
    @Test
    void testDeleteUserNotFound() throws Exception {
        willThrow(new UserNotFoundException("해당 아이디(99)를 가진 사용자를 찾을 수 없습니다."))
                .given(userService)
                .deleteUser(99L);

        mockMvc.perform(delete("/api/v1/user/99")).andExpect(status().isNotFound());
    }
}
