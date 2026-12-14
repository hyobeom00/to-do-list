package com.asdf.minilog.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verify;

import com.asdf.minilog.dto.ArticleResponseDto;
import com.asdf.minilog.entity.Article;
import com.asdf.minilog.entity.User;
import com.asdf.minilog.exception.ArticleNotFoundException;
import com.asdf.minilog.exception.NotAuthorizedException;
import com.asdf.minilog.exception.UserNotFoundException;
import com.asdf.minilog.repository.ArticleRepository;
import com.asdf.minilog.repository.UserRepository;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

// Mockito 기반으로 ArticleService의 게시글 CRUD 및 피드 조회 비즈니스 로직을 검증하는 단위 테스트
@ExtendWith(MockitoExtension.class)
class ArticleServiceTests {

    @Mock private ArticleRepository articleRepository;
    @Mock private UserRepository userRepository;
    @InjectMocks private ArticleService articleService;

    // 테스트용 Article 엔티티 생성 헬퍼 메서드 (중복 빌더 코드 최소화)
    private Article sampleArticle(Long id, String content, User author) {
        return Article.builder()
                .id(id)
                .content(content)
                .author(author)
                .createdAt(LocalDateTime.of(2026, 12, 11, 20, 0))
                .updatedAt(LocalDateTime.of(2026, 12, 11, 20, 0))
                .build();
    }

    // 유효한 작성자로 게시글 생성 시 저장 후 ArticleResponseDto 반환 검증
    @Test
    void testCreateArticleSuccess() {
        User author = User.builder().id(1L).username("alice").password("pw").build();
        Article saved = sampleArticle(10L, "새 글", author);
        given(userRepository.findById(1L)).willReturn(Optional.of(author));
        given(articleRepository.save(any(Article.class))).willReturn(saved);

        ArticleResponseDto result = articleService.createArticle("새 글", 1L);

        assertThat(result.getArticleId()).isEqualTo(10L);
        assertThat(result.getContent()).isEqualTo("새 글");
        assertThat(result.getAuthorId()).isEqualTo(1L);
        assertThat(result.getAuthorName()).isEqualTo("alice");
    }

    // 존재하지 않는 작성자 ID로 게시글 생성 시 UserNotFoundException 발생 검증
    @Test
    void testCreateArticleUserNotFoundThrowsException() {
        given(userRepository.findById(99L)).willReturn(Optional.empty());

        assertThatThrownBy(() -> articleService.createArticle("새 글", 99L))
                .isInstanceOf(UserNotFoundException.class);
    }

    // 작성자 본인이 존재하는 게시글의 본문을 수정하면 변경된 내용이 반영된 DTO 반환 검증
    // (v2 인증 도입: updateArticle(authorId, articleId, content) 시그니처 반영)
    @Test
    void testUpdateArticleSuccess() {
        User author = User.builder().id(1L).username("alice").password("pw").build();
        Article existing = sampleArticle(10L, "기존 글", author);
        given(articleRepository.findById(10L)).willReturn(Optional.of(existing));
        given(articleRepository.save(existing)).willReturn(existing);

        ArticleResponseDto result = articleService.updateArticle(1L, 10L, "수정 글");

        assertThat(result.getArticleId()).isEqualTo(10L);
        assertThat(result.getContent()).isEqualTo("수정 글");
    }

    // 작성자가 아닌 사용자가 게시글 수정을 시도하면 NotAuthorizedException 발생 검증
    @Test
    void testUpdateArticleNotAuthorizedThrowsException() {
        User author = User.builder().id(1L).username("alice").password("pw").build();
        Article existing = sampleArticle(10L, "기존 글", author);
        given(articleRepository.findById(10L)).willReturn(Optional.of(existing));

        assertThatThrownBy(() -> articleService.updateArticle(2L, 10L, "무단 수정"))
                .isInstanceOf(NotAuthorizedException.class);
    }

    // 존재하지 않는 게시글 수정 시 ArticleNotFoundException 발생 검증
    @Test
    void testUpdateArticleNotFoundThrowsException() {
        given(articleRepository.findById(999L)).willReturn(Optional.empty());

        assertThatThrownBy(() -> articleService.updateArticle(1L, 999L, "수정 글"))
                .isInstanceOf(ArticleNotFoundException.class);
    }

    // 작성자 본인이 존재하는 게시글 삭제 시 articleRepository.deleteById 호출 검증
    // (v2 인증 도입: deleteArticle(authorId, articleId) 시그니처 반영)
    @Test
    void testDeleteArticleSuccess() {
        User author = User.builder().id(1L).username("alice").password("pw").build();
        Article existing = sampleArticle(10L, "삭제할 글", author);
        given(articleRepository.findById(10L)).willReturn(Optional.of(existing));

        articleService.deleteArticle(1L, 10L);

        verify(articleRepository).deleteById(10L);
    }

    // 작성자가 아닌 사용자가 게시글 삭제를 시도하면 NotAuthorizedException 발생 검증
    @Test
    void testDeleteArticleNotAuthorizedThrowsException() {
        User author = User.builder().id(1L).username("alice").password("pw").build();
        Article existing = sampleArticle(10L, "삭제할 글", author);
        given(articleRepository.findById(10L)).willReturn(Optional.of(existing));

        assertThatThrownBy(() -> articleService.deleteArticle(2L, 10L))
                .isInstanceOf(NotAuthorizedException.class);
    }

    // 존재하지 않는 게시글 삭제 시 ArticleNotFoundException 발생 검증
    @Test
    void testDeleteArticleNotFoundThrowsException() {
        given(articleRepository.findById(999L)).willReturn(Optional.empty());

        assertThatThrownBy(() -> articleService.deleteArticle(1L, 999L))
                .isInstanceOf(ArticleNotFoundException.class);
    }

    // 게시글 단건 조회 성공 시 DTO 변환 결과 검증
    @Test
    void testGetArticleByIdSuccess() {
        User author = User.builder().id(1L).username("alice").password("pw").build();
        Article existing = sampleArticle(10L, "조회 글", author);
        given(articleRepository.findById(10L)).willReturn(Optional.of(existing));

        ArticleResponseDto result = articleService.getArticleById(10L);

        assertThat(result.getArticleId()).isEqualTo(10L);
        assertThat(result.getContent()).isEqualTo("조회 글");
    }

    // 존재하지 않는 게시글 단건 조회 시 ArticleNotFoundException 발생 검증
    @Test
    void testGetArticleByIdNotFoundThrowsException() {
        given(articleRepository.findById(999L)).willReturn(Optional.empty());

        assertThatThrownBy(() -> articleService.getArticleById(999L))
                .isInstanceOf(ArticleNotFoundException.class);
    }

    // 팔로워 ID 기준 팔로잉 사용자들의 피드 목록 조회 성공 검증
    @Test
    void testGetFeedListByFollowerIdSuccess() {
        User follower = User.builder().id(1L).username("alice").password("pw").build();
        User followee = User.builder().id(2L).username("bob").password("pw").build();
        Article feedArticle = sampleArticle(20L, "팔로잉 유저의 글", followee);
        given(userRepository.findById(1L)).willReturn(Optional.of(follower));
        given(articleRepository.findAllByFollowerId(1L)).willReturn(List.of(feedArticle));

        List<ArticleResponseDto> result = articleService.getFeedListByFollowerId(1L);

        assertThat(result).hasSize(1);
        assertThat(result.get(0).getArticleId()).isEqualTo(20L);
        assertThat(result.get(0).getAuthorName()).isEqualTo("bob");
    }

    // 존재하지 않는 사용자로 피드 조회 시 UserNotFoundException 발생 검증
    @Test
    void testGetFeedListByFollowerIdUserNotFoundThrowsException() {
        given(userRepository.findById(99L)).willReturn(Optional.empty());

        assertThatThrownBy(() -> articleService.getFeedListByFollowerId(99L))
                .isInstanceOf(UserNotFoundException.class);
    }

    // 특정 작성자 ID의 전체 게시글 목록 조회 성공 검증
    @Test
    void testGetArticleListByUserIdSuccess() {
        User author = User.builder().id(1L).username("alice").password("pw").build();
        Article article = sampleArticle(10L, "내 글", author);
        given(userRepository.findById(1L)).willReturn(Optional.of(author));
        given(articleRepository.findByAuthorId(1L)).willReturn(List.of(article));

        List<ArticleResponseDto> result = articleService.getArticleListByUserId(1L);

        assertThat(result).hasSize(1);
        assertThat(result.get(0).getContent()).isEqualTo("내 글");
    }

    // 존재하지 않는 작성자 ID로 게시글 목록 조회 시 UserNotFoundException 발생 검증
    @Test
    void testGetArticleListByUserIdUserNotFoundThrowsException() {
        given(userRepository.findById(99L)).willReturn(Optional.empty());

        assertThatThrownBy(() -> articleService.getArticleListByUserId(99L))
                .isInstanceOf(UserNotFoundException.class);
    }
}
