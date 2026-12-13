package com.asdf.minilog.controller;

import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.willDoNothing;
import static org.mockito.BDDMockito.willThrow;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.asdf.minilog.dto.ArticleRequestDto;
import com.asdf.minilog.dto.ArticleResponseDto;
import com.asdf.minilog.exception.ArticleNotFoundException;
import com.asdf.minilog.exception.UserNotFoundException;
import com.asdf.minilog.service.ArticleService;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.LocalDateTime;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.data.jpa.mapping.JpaMetamodelMappingContext;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

// ArticleController의 REST 엔드포인트와 예외 처리(404 등)를 검증하는 웹 계층 슬라이스 테스트
@WebMvcTest(ArticleController.class)
@MockBean(JpaMetamodelMappingContext.class)
class ArticleControllerTests {

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @MockBean private ArticleService articleService;

    // POST /api/v1/article -> 게시글 생성 성공 시 200 OK와 생성된 게시글 DTO 반환 검증
    @Test
    void testCreateArticle() throws Exception {
        ArticleRequestDto request =
                ArticleRequestDto.builder().content("첫 번째 게시글").authorId(1L).build();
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
                        post("/api/v1/article")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.articleId").value(10L))
                .andExpect(jsonPath("$.content").value("첫 번째 게시글"))
                .andExpect(jsonPath("$.authorId").value(1L))
                .andExpect(jsonPath("$.authorName").value("alice"));
    }

    // POST /api/v1/article -> 작성자 ID가 존재하지 않을 때 404 Not Found 반환 검증
    @Test
    void testCreateArticleUserNotFound() throws Exception {
        ArticleRequestDto request =
                ArticleRequestDto.builder().content("게시글").authorId(99L).build();
        given(articleService.createArticle(eq("게시글"), eq(99L)))
                .willThrow(new UserNotFoundException("해당 아이디(99)를 가진 사용자를 찾을 수 없습니다."));

        mockMvc.perform(
                        post("/api/v1/article")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isNotFound());
    }

    // GET /api/v1/article/{articleId} -> 게시글 단건 조회 성공 시 200 OK와 내용 반환 검증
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

        mockMvc.perform(get("/api/v1/article/10"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.articleId").value(10L))
                .andExpect(jsonPath("$.content").value("조회 게시글"));
    }

    // GET /api/v1/article/{articleId} -> 게시글이 없을 때 ArticleNotFoundException -> 404 반환 검증
    @Test
    void testGetArticleNotFound() throws Exception {
        given(articleService.getArticleById(999L))
                .willThrow(new ArticleNotFoundException("해당 아이디(999)를 가진 게시글을 찾을 수 없습니다."));

        mockMvc.perform(get("/api/v1/article/999")).andExpect(status().isNotFound());
    }

    // PUT /api/v1/article/{articleId} -> 게시글 수정 성공 시 200 OK와 변경된 내용 반환 검증
    @Test
    void testUpdateArticle() throws Exception {
        ArticleRequestDto request =
                ArticleRequestDto.builder().content("수정된 게시글").authorId(1L).build();
        ArticleResponseDto response =
                ArticleResponseDto.builder()
                        .articleId(10L)
                        .content("수정된 게시글")
                        .authorId(1L)
                        .authorName("alice")
                        .createdAt(LocalDateTime.of(2026, 12, 11, 20, 0))
                        .build();
        given(articleService.updateArticle(10L, "수정된 게시글")).willReturn(response);

        mockMvc.perform(
                        put("/api/v1/article/10")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content").value("수정된 게시글"));
    }

    // DELETE /api/v1/article/{articleId} -> 게시글 삭제 성공 시 204 No Content 반환 및 서비스 호출 검증
    @Test
    void testDeleteArticle() throws Exception {
        willDoNothing().given(articleService).deleteArticle(10L);

        mockMvc.perform(delete("/api/v1/article/10")).andExpect(status().isNoContent());
        verify(articleService).deleteArticle(10L);
    }

    // DELETE /api/v1/article/{articleId} -> 삭제할 게시글이 없을 때 404 Not Found 반환 검증
    @Test
    void testDeleteArticleNotFound() throws Exception {
        willThrow(new ArticleNotFoundException("해당 아이디(999)를 가진 게시글을 찾을 수 없습니다."))
                .given(articleService)
                .deleteArticle(999L);

        mockMvc.perform(delete("/api/v1/article/999")).andExpect(status().isNotFound());
    }

    // GET /api/v1/article?authorId=1 -> 특정 작성자의 게시글 목록 조회 성공 검증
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

        mockMvc.perform(get("/api/v1/article").param("authorId", "1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].articleId").value(10L))
                .andExpect(jsonPath("$[0].authorId").value(1L));
    }
}
