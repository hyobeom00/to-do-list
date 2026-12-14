package com.asdf.minilog.controller;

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
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.asdf.minilog.config.SecurityConfig;
import com.asdf.minilog.dto.ArticleRequestDto;
import com.asdf.minilog.dto.ArticleResponseDto;
import com.asdf.minilog.entity.Role;
import com.asdf.minilog.exception.ArticleNotFoundException;
import com.asdf.minilog.exception.NotAuthorizedException;
import com.asdf.minilog.exception.UserNotFoundException;
import com.asdf.minilog.security.JwtAuthenticationEntryPoint;
import com.asdf.minilog.security.JwtUtil;
import com.asdf.minilog.security.MinilogGrantedAuthority;
import com.asdf.minilog.security.MinilogUserDetails;
import com.asdf.minilog.service.ArticleService;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.LocalDateTime;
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

// ArticleController의 v2 REST 엔드포인트, 인증 주체(@AuthenticationPrincipal), 예외 응답(401/403/404)을 검증
@WebMvcTest(ArticleController.class)
@Import({SecurityConfig.class, JwtAuthenticationEntryPoint.class})
@MockBean(JpaMetamodelMappingContext.class)
class ArticleControllerTests {

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @MockBean private ArticleService articleService;
    @MockBean private JwtUtil jwtUtil;
    @MockBean private UserDetailsService userDetailsService;

    // 인증된 작성자(MinilogUserDetails) 생성 헬퍼
    private MinilogUserDetails authorUser(Long id, String username) {
        return new MinilogUserDetails(
                id, username, "pw", List.of(new MinilogGrantedAuthority(Role.ROLE_AUTHOR)));
    }

    // POST /api/v2/article -> 인증 주체의 userId로 게시글 생성 성공 시 200 OK 반환 검증
    @Test
    void testCreateArticle() throws Exception {
        ArticleRequestDto request = ArticleRequestDto.builder().content("첫 번째 게시글").build();
        ArticleResponseDto response =
                ArticleResponseDto.builder()
                        .articleId(10L)
                        .content("첫 번째 게시글")
                        .authorId(1L)
                        .authorName("alice")
                        .createdAt(LocalDateTime.of(2026, 12, 11, 20, 0))
                        .build();
        given(articleService.createArticle(eq("첫 번째 게시글"), eq(1L))).willReturn(response);

        mockMvc.perform(
                        post("/api/v2/article")
                                .with(user(authorUser(1L, "alice")))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.articleId").value(10L))
                .andExpect(jsonPath("$.content").value("첫 번째 게시글"))
                .andExpect(jsonPath("$.authorId").value(1L))
                .andExpect(jsonPath("$.authorName").value("alice"));
    }

    // POST /api/v2/article -> 작성자 ID가 DB에 존재하지 않을 때 404 Not Found 반환 검증
    @Test
    void testCreateArticleUserNotFound() throws Exception {
        ArticleRequestDto request = ArticleRequestDto.builder().content("게시글").build();
        given(articleService.createArticle(eq("게시글"), eq(99L)))
                .willThrow(new UserNotFoundException("해당 아이디(99)를 가진 사용자를 찾을 수 없습니다."));

        mockMvc.perform(
                        post("/api/v2/article")
                                .with(user(authorUser(99L, "ghost")))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isNotFound());
    }

    // GET /api/v2/article/{articleId} -> 게시글 단건 조회 성공 시 200 OK와 내용 반환 검증
    @Test
    void testGetArticle() throws Exception {
        ArticleResponseDto response =
                ArticleResponseDto.builder()
                        .articleId(10L)
                        .content("조회 게시글")
                        .authorId(1L)
                        .authorName("alice")
                        .createdAt(LocalDateTime.of(2026, 12, 11, 20, 0))
                        .build();
        given(articleService.getArticleById(10L)).willReturn(response);

        mockMvc.perform(get("/api/v2/article/10").with(user(authorUser(1L, "alice"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.articleId").value(10L))
                .andExpect(jsonPath("$.content").value("조회 게시글"));
    }

    // GET /api/v2/article/{articleId} -> 게시글이 없을 때 ArticleNotFoundException -> 404 반환 검증
    @Test
    void testGetArticleNotFound() throws Exception {
        given(articleService.getArticleById(999L))
                .willThrow(new ArticleNotFoundException("해당 아이디(999)를 가진 게시글을 찾을 수 없습니다."));

        mockMvc.perform(get("/api/v2/article/999").with(user(authorUser(1L, "alice"))))
                .andExpect(status().isNotFound());
    }

    // PUT /api/v2/article/{articleId} -> 작성자 본인의 게시글 수정 성공 시 200 OK 반환 검증
    // (v2 인증 도입: updateArticle(userId, articleId, content) 시그니처 반영)
    @Test
    void testUpdateArticle() throws Exception {
        ArticleRequestDto request = ArticleRequestDto.builder().content("수정된 게시글").build();
        ArticleResponseDto response =
                ArticleResponseDto.builder()
                        .articleId(10L)
                        .content("수정된 게시글")
                        .authorId(1L)
                        .authorName("alice")
                        .createdAt(LocalDateTime.of(2026, 12, 11, 20, 0))
                        .build();
        given(articleService.updateArticle(1L, 10L, "수정된 게시글")).willReturn(response);

        mockMvc.perform(
                        put("/api/v2/article/10")
                                .with(user(authorUser(1L, "alice")))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content").value("수정된 게시글"));
    }

    // PUT /api/v2/article/{articleId} -> 작성자가 아닌 사용자의 수정 시도 시 403 Forbidden 반환 검증
    @Test
    void testUpdateArticleNotAuthorizedReturnsForbidden() throws Exception {
        ArticleRequestDto request = ArticleRequestDto.builder().content("무단 수정").build();
        given(articleService.updateArticle(2L, 10L, "무단 수정"))
                .willThrow(new NotAuthorizedException("게시글 작성자만 수정할 수 있습니다."));

        mockMvc.perform(
                        put("/api/v2/article/10")
                                .with(user(authorUser(2L, "bob")))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isForbidden());
    }

    // DELETE /api/v2/article/{articleId} -> 작성자 본인의 게시글 삭제 성공 시 204 No Content 반환 검증
    // (v2 인증 도입: deleteArticle(userId, articleId) 시그니처 반영)
    @Test
    void testDeleteArticle() throws Exception {
        willDoNothing().given(articleService).deleteArticle(1L, 10L);

        mockMvc.perform(delete("/api/v2/article/10").with(user(authorUser(1L, "alice"))))
                .andExpect(status().isNoContent());
        verify(articleService).deleteArticle(1L, 10L);
    }

    // DELETE /api/v2/article/{articleId} -> 삭제할 게시글이 없을 때 404 Not Found 반환 검증
    @Test
    void testDeleteArticleNotFound() throws Exception {
        willThrow(new ArticleNotFoundException("해당 아이디(999)를 가진 게시글을 찾을 수 없습니다."))
                .given(articleService)
                .deleteArticle(1L, 999L);

        mockMvc.perform(delete("/api/v2/article/999").with(user(authorUser(1L, "alice"))))
                .andExpect(status().isNotFound());
    }

    // GET /api/v2/article?authorId=1 -> 특정 작성자의 게시글 목록 조회 성공 검증
    @Test
    void testGetArticleByUserId() throws Exception {
        List<ArticleResponseDto> articles =
                List.of(
                        ArticleResponseDto.builder()
                                .articleId(10L)
                                .content("유저 게시글")
                                .authorId(1L)
                                .authorName("alice")
                                .createdAt(LocalDateTime.of(2026, 12, 11, 20, 0))
                                .build());
        given(articleService.getArticleListByUserId(1L)).willReturn(articles);

        mockMvc.perform(
                        get("/api/v2/article")
                                .param("authorId", "1")
                                .with(user(authorUser(1L, "alice"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].articleId").value(10L))
                .andExpect(jsonPath("$[0].authorId").value(1L));
    }
}
