package com.asdf.minilog.controller;

import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.willDoNothing;
import static org.mockito.BDDMockito.willThrow;
import static org.mockito.Mockito.verify;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.asdf.minilog.config.SecurityConfig;
import com.asdf.minilog.dto.FollowRequestDto;
import com.asdf.minilog.dto.FollowResponseDto;
import com.asdf.minilog.entity.Role;
import com.asdf.minilog.exception.UserNotFoundException;
import com.asdf.minilog.security.JwtAuthenticationEntryPoint;
import com.asdf.minilog.security.JwtUtil;
import com.asdf.minilog.security.MinilogGrantedAuthority;
import com.asdf.minilog.security.MinilogUserDetails;
import com.asdf.minilog.service.FollowService;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.data.jpa.mapping.JpaMetamodelMappingContext;
import org.springframework.http.MediaType;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.test.web.servlet.MockMvc;

// FollowController의 v2 팔로우/언팔로우/팔로잉 목록 조회 API 및 인증 주체 연동을 검증하는 슬라이스 테스트
@WebMvcTest(FollowController.class)
@Import({SecurityConfig.class, JwtAuthenticationEntryPoint.class})
@MockBean(JpaMetamodelMappingContext.class)
class FollowControllerTests {

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @MockBean private FollowService followService;
    @MockBean private JwtUtil jwtUtil;
    @MockBean private UserDetailsService userDetailsService;

    private MinilogUserDetails authorUser(Long id, String username) {
        return new MinilogUserDetails(
                id, username, "pw", List.of(new MinilogGrantedAuthority(Role.ROLE_AUTHOR)));
    }

    // POST /api/v2/follow -> 인증된 사용자(followerId=1)의 팔로우 성공 시 200 OK 반환 검증
    @Test
    void testFollow() throws Exception {
        FollowRequestDto request = FollowRequestDto.builder().followeeId(2L).build();
        FollowResponseDto response =
                FollowResponseDto.builder().followerId(1L).followeeId(2L).build();
        given(followService.follow(1L, 2L)).willReturn(response);

        mockMvc.perform(
                        post("/api/v2/follow")
                                .with(user(authorUser(1L, "alice")))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.followerId").value(1L))
                .andExpect(jsonPath("$.followeeId").value(2L));
    }

    // POST /api/v2/follow -> 자기 자신을 팔로우하려 할 때 IllegalArgumentException -> 400 Bad Request 반환 검증
    @Test
    void testFollowSelfReturnsBadRequest() throws Exception {
        FollowRequestDto request = FollowRequestDto.builder().followeeId(1L).build();
        given(followService.follow(1L, 1L))
                .willThrow(new IllegalArgumentException("자신을 팔로우할 수 없습니다."));

        mockMvc.perform(
                        post("/api/v2/follow")
                                .with(user(authorUser(1L, "alice")))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isBadRequest());
    }

    // DELETE /api/v2/follow/{followeeId} -> 인증된 사용자 기준으로 언팔로우 성공 시 200 OK 반환 검증
    // (v2에서는 followerId를 경로 변수 대신 @AuthenticationPrincipal에서 추출)
    @Test
    void testUnfollow() throws Exception {
        willDoNothing().given(followService).unfollow(1L, 2L);

        mockMvc.perform(delete("/api/v2/follow/2").with(user(authorUser(1L, "alice"))))
                .andExpect(status().isOk());
        verify(followService).unfollow(1L, 2L);
    }

    // DELETE /api/v2/follow/{followeeId} -> 팔로우 관계가 없을 때 404 Not Found 반환 검증
    @Test
    void testUnfollowNotFound() throws Exception {
        willThrow(new UserNotFoundException("Follow를 찾을 수 없습니다."))
                .given(followService)
                .unfollow(1L, 99L);

        mockMvc.perform(delete("/api/v2/follow/99").with(user(authorUser(1L, "alice"))))
                .andExpect(status().isNotFound());
    }

    // GET /api/v2/follow/{followerId} -> 특정 사용자의 팔로잉 목록 조회 시 200 OK와 리스트 반환 검증
    @Test
    void testGetFollowList() throws Exception {
        List<FollowResponseDto> follows =
                List.of(
                        FollowResponseDto.builder().followerId(1L).followeeId(2L).build(),
                        FollowResponseDto.builder().followerId(1L).followeeId(3L).build());
        given(followService.getFollowList(1L)).willReturn(follows);

        mockMvc.perform(get("/api/v2/follow/1").with(user(authorUser(1L, "alice"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].followeeId").value(2L))
                .andExpect(jsonPath("$[1].followeeId").value(3L));
    }
}
