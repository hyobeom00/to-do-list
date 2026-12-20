package com.asdf.minilog.graphql;

import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verify;

import com.asdf.minilog.config.GraphQLConfig;
import com.asdf.minilog.config.SecurityConfig;
import com.asdf.minilog.dto.ArticleResponseDto;
import com.asdf.minilog.dto.FollowResponseDto;
import com.asdf.minilog.dto.UserResponseDto;
import com.asdf.minilog.entity.Role;
import com.asdf.minilog.exception.ArticleNotFoundException;
import com.asdf.minilog.exception.MinilogGraphQLExceptionResolver;
import com.asdf.minilog.security.JwtAuthenticationEntryPoint;
import com.asdf.minilog.security.JwtRequestFilter;
import com.asdf.minilog.security.JwtUtil;
import com.asdf.minilog.security.MinilogGrantedAuthority;
import com.asdf.minilog.security.MinilogUserDetails;
import com.asdf.minilog.service.ArticleService;
import com.asdf.minilog.service.FollowService;
import com.asdf.minilog.service.UserService;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.graphql.GraphQlTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.data.jpa.mapping.JpaMetamodelMappingContext;
import org.springframework.graphql.execution.ErrorType;
import org.springframework.graphql.test.tester.GraphQlTester;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.userdetails.UserDetailsService;

@GraphQlTest(GraphQLQueryController.class)
@Import({
    GraphQLConfig.class,
    MinilogGraphQLExceptionResolver.class,
    SecurityConfig.class,
    JwtAuthenticationEntryPoint.class,
    JwtRequestFilter.class
})
@MockBean(JpaMetamodelMappingContext.class)
class GraphQLQueryControllerTests {

    @Autowired private GraphQlTester graphQlTester;

    @MockBean private ArticleService articleService;
    @MockBean private FollowService followService;
    @MockBean private UserService userService;
    @MockBean private JwtUtil jwtUtil;
    @MockBean private UserDetailsService userDetailsService;

    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    private void authenticate(Long userId, String username, Role... roles) {
        List<MinilogGrantedAuthority> authorities =
                Arrays.stream(roles).map(MinilogGrantedAuthority::new).toList();
        MinilogUserDetails principal =
                new MinilogUserDetails(userId, username, "encoded", authorities);
        UsernamePasswordAuthenticationToken auth =
                new UsernamePasswordAuthenticationToken(principal, null, authorities);
        SecurityContextHolder.getContext().setAuthentication(auth);
    }

    @Test
    void testGetArticles() {
        authenticate(10L, "alice", Role.ROLE_AUTHOR);
        ArticleResponseDto article =
                ArticleResponseDto.builder()
                        .articleId(1L)
                        .content("Hello GraphQL")
                        .authorId(10L)
                        .authorName("alice")
                        .createdAt(LocalDateTime.of(2026, 1, 1, 12, 0))
                        .build();
        given(articleService.getArticleListByUserId(10L)).willReturn(List.of(article));

        graphQlTester
                .document(
                        """
                        query {
                            getArticles(userId: 10) {
                                articleId
                                content
                                authorId
                                authorName
                                createdAt
                            }
                        }
                        """)
                .execute()
                .path("getArticles[0].articleId")
                .entity(Long.class)
                .isEqualTo(1L)
                .path("getArticles[0].content")
                .entity(String.class)
                .isEqualTo("Hello GraphQL")
                .path("getArticles[0].authorName")
                .entity(String.class)
                .isEqualTo("alice");
    }

    @Test
    void testGetArticleNotFoundReturnsNotFoundErrorType() {
        authenticate(10L, "alice", Role.ROLE_AUTHOR);
        given(articleService.getArticleById(999L))
                .willThrow(new ArticleNotFoundException("Article not found: 999"));

        graphQlTester
                .document(
                        """
                        query {
                            getArticle(articleId: 999) {
                                articleId
                                content
                            }
                        }
                        """)
                .execute()
                .errors()
                .expect(
                        error ->
                                error.getErrorType() == ErrorType.NOT_FOUND
                                        && "Article not found: 999".equals(error.getMessage()))
                .verify();
    }

    @Test
    void testGetFeedListUsesAuthenticatedUser() {
        authenticate(10L, "alice", Role.ROLE_AUTHOR);
        ArticleResponseDto feedArticle =
                ArticleResponseDto.builder()
                        .articleId(2L)
                        .content("Feed Item")
                        .authorId(20L)
                        .authorName("bob")
                        .createdAt(LocalDateTime.of(2026, 1, 2, 9, 30))
                        .build();
        given(articleService.getFeedListByFollowerId(10L)).willReturn(List.of(feedArticle));

        graphQlTester
                .document(
                        """
                        query {
                            getFeedList {
                                articleId
                                content
                                authorName
                            }
                        }
                        """)
                .execute()
                .path("getFeedList[0].articleId")
                .entity(Long.class)
                .isEqualTo(2L)
                .path("getFeedList[0].content")
                .entity(String.class)
                .isEqualTo("Feed Item");

        verify(articleService).getFeedListByFollowerId(10L);
    }

    @Test
    void testGetFollowList() {
        authenticate(10L, "alice", Role.ROLE_AUTHOR);
        FollowResponseDto follow =
                FollowResponseDto.builder().followerId(10L).followeeId(20L).build();
        given(followService.getFollowList(10L)).willReturn(List.of(follow));

        graphQlTester
                .document(
                        """
                        query {
                            getFollowList(followerId: 10) {
                                followerId
                                followeeId
                            }
                        }
                        """)
                .execute()
                .path("getFollowList[0].followerId")
                .entity(Long.class)
                .isEqualTo(10L)
                .path("getFollowList[0].followeeId")
                .entity(Long.class)
                .isEqualTo(20L);
    }

    @Test
    void testGetUsersAsAdminSucceeds() {
        authenticate(1L, "admin", Role.ROLE_ADMIN);
        UserResponseDto user = UserResponseDto.builder().id(10L).username("alice").build();
        given(userService.getUsers()).willReturn(List.of(user));

        graphQlTester
                .document(
                        """
                        query {
                            getUsers {
                                id
                                username
                            }
                        }
                        """)
                .execute()
                .path("getUsers[0].id")
                .entity(Long.class)
                .isEqualTo(10L)
                .path("getUsers[0].username")
                .entity(String.class)
                .isEqualTo("alice");
    }

    @Test
    void testGetUsersAsAuthorReturnsForbidden() {
        authenticate(10L, "alice", Role.ROLE_AUTHOR);

        graphQlTester
                .document(
                        """
                        query {
                            getUsers {
                                id
                                username
                            }
                        }
                        """)
                .execute()
                .errors()
                .expect(error -> error.getErrorType() == ErrorType.FORBIDDEN)
                .verify();
    }

    @Test
    void testGetUserByIdFoundAndNotFound() {
        authenticate(10L, "alice", Role.ROLE_AUTHOR);
        UserResponseDto user = UserResponseDto.builder().id(10L).username("alice").build();
        given(userService.getUserById(10L)).willReturn(Optional.of(user));
        given(userService.getUserById(999L)).willReturn(Optional.empty());

        graphQlTester
                .document(
                        """
                        query {
                            getUserById(userId: 10) {
                                id
                                username
                            }
                        }
                        """)
                .execute()
                .path("getUserById.id")
                .entity(Long.class)
                .isEqualTo(10L)
                .path("getUserById.username")
                .entity(String.class)
                .isEqualTo("alice");

        graphQlTester
                .document(
                        """
                        query {
                            getUserById(userId: 999) {
                                id
                                username
                            }
                        }
                        """)
                .execute()
                .path("getUserById")
                .valueIsNull();
    }
}
