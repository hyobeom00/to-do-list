package com.asdf.minilog.controller;

import static org.mockito.BDDMockito.given;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.asdf.minilog.dto.ArticleResponseDto;
import com.asdf.minilog.exception.UserNotFoundException;
import com.asdf.minilog.service.ArticleService;
import java.time.LocalDateTime;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.data.jpa.mapping.JpaMetamodelMappingContext;
import org.springframework.test.web.servlet.MockMvc;

// FeedController의 피드 조회 API를 검증하는 웹 계층 슬라이스 테스트
@WebMvcTest(FeedController.class)
@MockBean(JpaMetamodelMappingContext.class)
class FeedControllerTests {

    @Autowired private MockMvc mockMvc;
    @MockBean private ArticleService articleService;

    // GET /api/v1/feed?followerId=1 -> 팔로잉 중인 사용자들의 게시글 목록(피드) 조회 성공 검증
    @Test
    void testGetFeedList() throws Exception {
        List<ArticleResponseDto> feed =
                List.of(
                        ArticleResponseDto.builder()
                                .articleId(20L)
                                .content("최신 피드 글")
                                .authorId(2L)
                                .authorName("bob")
                                .createdAt(LocalDateTime.of(2026, 12, 11, 20, 10))
                                .build());
        given(articleService.getFeedListByFollowerId(1L)).willReturn(feed);

        mockMvc.perform(get("/api/v1/feed").param("followerId", "1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].articleId").value(20L))
                .andExpect(jsonPath("$[0].authorName").value("bob"));
    }

    // GET /api/v1/feed?followerId=99 -> 존재하지 않는 사용자로 피드 조회 시 404 Not Found 반환 검증
    @Test
    void testGetFeedListUserNotFound() throws Exception {
        given(articleService.getFeedListByFollowerId(99L))
                .willThrow(new UserNotFoundException("해당 아이디(99)를 가진 사용자를 찾을 수 없습니다."));

        mockMvc.perform(get("/api/v1/feed").param("followerId", "99"))
                .andExpect(status().isNotFound());
    }
}
