package com.asdf.minilog.controller;

import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verify;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.asdf.minilog.config.SecurityConfig;
import com.asdf.minilog.dto.ArticleResponseDto;
import com.asdf.minilog.entity.Role;
import com.asdf.minilog.exception.UserNotFoundException;
import com.asdf.minilog.security.JwtAuthenticationEntryPoint;
import com.asdf.minilog.security.JwtUtil;
import com.asdf.minilog.security.MinilogGrantedAuthority;
import com.asdf.minilog.security.MinilogUserDetails;
import com.asdf.minilog.service.ArticleService;
import java.time.LocalDateTime;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.data.jpa.mapping.JpaMetamodelMappingContext;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.test.web.servlet.MockMvc;

// FeedController의 v2 피드 조회 API 및 @AuthenticationPrincipal 기반 IDOR 방지를 검증하는 슬라이스 테스트
@WebMvcTest(FeedController.class)
@Import({SecurityConfig.class, JwtAuthenticationEntryPoint.class})
@MockBean(JpaMetamodelMappingContext.class)
class FeedControllerTests {

    @Autowired private MockMvc mockMvc;
    @MockBean private ArticleService articleService;
    @MockBean private JwtUtil jwtUtil;
    @MockBean private UserDetailsService userDetailsService;

    private MinilogUserDetails authorUser(Long id, String username) {
        return new MinilogUserDetails(
                id, username, "pw", List.of(new MinilogGrantedAuthority(Role.ROLE_AUTHOR)));
    }

    // GET /api/v2/feed -> 로그인한 본인의 피드 목록 조회 성공 검증 (쿼리 파라미터 followerId로 타인 ID를 넘겨도 무시)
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

        mockMvc.perform(
                        get("/api/v2/feed")
                                .param("followerId", "2")
                                .with(user(authorUser(1L, "alice"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].articleId").value(20L))
                .andExpect(jsonPath("$[0].authorName").value("bob"));

        verify(articleService).getFeedListByFollowerId(1L);
    }

    // GET /api/v2/feed -> 인증 주체에 해당하는 사용자가 DB에 없을 때 404 Not Found 반환 검증
    @Test
    void testGetFeedListUserNotFound() throws Exception {
        given(articleService.getFeedListByFollowerId(99L))
                .willThrow(new UserNotFoundException("해당 아이디(99)를 가진 사용자를 찾을 수 없습니다."));

        mockMvc.perform(get("/api/v2/feed").with(user(authorUser(99L, "ghost"))))
                .andExpect(status().isNotFound());
    }
}
