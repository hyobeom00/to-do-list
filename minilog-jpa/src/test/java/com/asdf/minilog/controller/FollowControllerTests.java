package com.asdf.minilog.controller;

import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.willDoNothing;
import static org.mockito.BDDMockito.willThrow;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.asdf.minilog.dto.FollowRequestDto;
import com.asdf.minilog.dto.FollowResponseDto;
import com.asdf.minilog.exception.UserNotFoundException;
import com.asdf.minilog.service.FollowService;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.data.jpa.mapping.JpaMetamodelMappingContext;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

// FollowController의 팔로우/언팔로우/팔로잉 목록 조회 API를 검증하는 웹 계층 슬라이스 테스트
@WebMvcTest(FollowController.class)
@MockBean(JpaMetamodelMappingContext.class)
class FollowControllerTests {

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @MockBean private FollowService followService;

    // POST /api/v1/follow -> 팔로우 성공 시 200 OK와 followerId/followeeId 반환 검증
    @Test
    void testFollow() throws Exception {
        FollowRequestDto request = FollowRequestDto.builder().followerId(1L).followeeId(2L).build();
        FollowResponseDto response =
                FollowResponseDto.builder().followerId(1L).followeeId(2L).build();
        given(followService.follow(1L, 2L)).willReturn(response);

        mockMvc.perform(
                        post("/api/v1/follow")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.followerId").value(1L))
                .andExpect(jsonPath("$.followeeId").value(2L));
    }

    // POST /api/v1/follow -> 자기 자신을 팔로우하려 할 때 IllegalArgumentException -> 400 Bad Request 반환 검증
    @Test
    void testFollowSelfReturnsBadRequest() throws Exception {
        FollowRequestDto request = FollowRequestDto.builder().followerId(1L).followeeId(1L).build();
        given(followService.follow(1L, 1L))
                .willThrow(new IllegalArgumentException("자신을 팔로우할 수 없습니다."));

        mockMvc.perform(
                        post("/api/v1/follow")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isBadRequest());
    }

    // DELETE /api/v1/follow/{followerId}/{followeeId} -> 언팔로우 성공 시 200 OK 및 서비스 호출 검증
    @Test
    void testUnfollow() throws Exception {
        willDoNothing().given(followService).unfollow(1L, 2L);

        mockMvc.perform(delete("/api/v1/follow/1/2")).andExpect(status().isOk());
        verify(followService).unfollow(1L, 2L);
    }

    // DELETE /api/v1/follow/{followerId}/{followeeId} -> 팔로우 관계가 없을 때 404 Not Found 반환 검증
    @Test
    void testUnfollowNotFound() throws Exception {
        willThrow(new UserNotFoundException("Follow를 찾을 수 없습니다."))
                .given(followService)
                .unfollow(1L, 99L);

        mockMvc.perform(delete("/api/v1/follow/1/99")).andExpect(status().isNotFound());
    }

    // GET /api/v1/follow/{followerId} -> 특정 사용자의 팔로잉 목록 조회 시 200 OK와 리스트 반환 검증
    @Test
    void testGetFollowList() throws Exception {
        List<FollowResponseDto> follows =
                List.of(
                        FollowResponseDto.builder().followerId(1L).followeeId(2L).build(),
                        FollowResponseDto.builder().followerId(1L).followeeId(3L).build());
        given(followService.getFollowList(1L)).willReturn(follows);

        mockMvc.perform(get("/api/v1/follow/1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].followeeId").value(2L))
                .andExpect(jsonPath("$[1].followeeId").value(3L));
    }
}
