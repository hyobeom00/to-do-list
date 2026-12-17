package com.asdf.minilog.graphql;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verify;

import com.asdf.minilog.config.GraphQLConfig;
import com.asdf.minilog.config.SecurityConfig;
import com.asdf.minilog.dto.ArticleResponseDto;
import com.asdf.minilog.dto.FollowResponseDto;
import com.asdf.minilog.dto.UserRequestDto;
import com.asdf.minilog.dto.UserResponseDto;
import com.asdf.minilog.entity.Role;
import com.asdf.minilog.exception.MinilogGraphQLExceptionResolver;
import com.asdf.minilog.exception.NotAuthorizedException;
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

@GraphQlTest(GraphQLMutationController.class)
@Import({
    GraphQLConfig.class,
    MinilogGraphQLExceptionResolver.class,
    SecurityConfig.class,
    JwtAuthenticationEntryPoint.class,
    JwtRequestFilter.class
})
@MockBean(JpaMetamodelMappingContext.class)
class GraphQLMutationControllerTests {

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
    void testCreateArticle() {
        authenticate(10L, "alice", Role.ROLE_AUTHOR);
        ArticleResponseDto created =
                ArticleResponseDto.builder()
                        .articleId(1L)
                        .content("New Post")
                        .authorId(10L)
                        .authorName("alice")
                        .createdAt(LocalDateTime.of(2026, 1, 1, 12, 0))
                        .build();
        given(articleService.createArticle("New Post", 10L)).willReturn(created);

        graphQlTester
                .document(
                        """
                        mutation {
                            createArticle(input: { content: "New Post" }) {
                                articleId
                                content
                                authorId
                                authorName
                            }
                        }
                        """)
                .execute()
                .path("createArticle.articleId")
                .entity(Long.class)
                .isEqualTo(1L)
                .path("createArticle.content")
                .entity(String.class)
                .isEqualTo("New Post");
    }

    @Test
    void testUpdateArticleNotAuthorizedReturnsForbidden() {
        authenticate(10L, "alice", Role.ROLE_AUTHOR);
        given(articleService.updateArticle(10L, 1L, "Edited"))
                .willThrow(new NotAuthorizedException("Not authorized to update this article"));

        graphQlTester
                .document(
                        """
                        mutation {
                            updateArticle(input: { articleId: 1, content: "Edited" }) {
                                articleId
                                content
                            }
                        }
                        """)
                .execute()
                .errors()
                .expect(error -> error.getErrorType() == ErrorType.FORBIDDEN)
                .verify();
    }

    @Test
    void testDeleteArticle() {
        authenticate(10L, "alice", Role.ROLE_AUTHOR);

        graphQlTester
                .document(
                        """
                        mutation {
                            deleteArticle(articleId: 1)
                        }
                        """)
                .execute()
                .path("deleteArticle")
                .entity(Boolean.class)
                .isEqualTo(true);

        verify(articleService).deleteArticle(10L, 1L);
    }

    @Test
    void testFollowAndSelfFollowBadRequest() {
        authenticate(10L, "alice", Role.ROLE_AUTHOR);
        FollowResponseDto follow =
                FollowResponseDto.builder().followerId(10L).followeeId(20L).build();
        given(followService.follow(10L, 20L)).willReturn(follow);
        given(followService.follow(10L, 10L))
                .willThrow(new IllegalArgumentException("자기 자신을 팔로우할 수 없습니다."));

        graphQlTester
                .document(
                        """
                        mutation {
                            follow(followeeId: 20) {
                                followerId
                                followeeId
                            }
                        }
                        """)
                .execute()
                .path("follow.followeeId")
                .entity(Long.class)
                .isEqualTo(20L);

        graphQlTester
                .document(
                        """
                        mutation {
                            follow(followeeId: 10) {
                                followerId
                                followeeId
                            }
                        }
                        """)
                .execute()
                .errors()
                .expect(error -> error.getErrorType() == ErrorType.BAD_REQUEST)
                .verify();
    }

    @Test
    void testUnfollow() {
        authenticate(10L, "alice", Role.ROLE_AUTHOR);

        graphQlTester
                .document(
                        """
                        mutation {
                            unfollow(followeeId: 20)
                        }
                        """)
                .execute()
                .path("unfollow")
                .entity(Boolean.class)
                .isEqualTo(true);

        verify(followService).unfollow(10L, 20L);
    }

    @Test
    void testCreateAndUpdateUser() {
        authenticate(10L, "alice", Role.ROLE_AUTHOR);
        UserResponseDto created = UserResponseDto.builder().id(10L).username("alice").build();
        UserResponseDto updated = UserResponseDto.builder().id(10L).username("alice2").build();
        given(userService.createUser(any(UserRequestDto.class))).willReturn(created);
        given(
                        userService.updateUser(
                                any(MinilogUserDetails.class), eq(10L), any(UserRequestDto.class)))
                .willReturn(updated);

        graphQlTester
                .document(
                        """
                        mutation {
                            createUser(input: { username: "alice", password: "secret" }) {
                                id
                                username
                            }
                        }
                        """)
                .execute()
                .path("createUser.username")
                .entity(String.class)
                .isEqualTo("alice");

        graphQlTester
                .document(
                        """
mutation {
    updateUser(input: { userId: 10, username: "alice2", password: "secret2" }) {
        id
        username
    }
}
""")
                .execute()
                .path("updateUser.username")
                .entity(String.class)
                .isEqualTo("alice2");
    }

    @Test
    void testDeleteUserAsAdminSucceeds() {
        authenticate(1L, "admin", Role.ROLE_ADMIN);

        graphQlTester
                .document(
                        """
                        mutation {
                            deleteUser(userId: 10)
                        }
                        """)
                .execute()
                .path("deleteUser")
                .entity(Boolean.class)
                .isEqualTo(true);

        verify(userService).deleteUser(10L);
    }

    @Test
    void testDeleteUserAsAuthorReturnsForbidden() {
        authenticate(10L, "alice", Role.ROLE_AUTHOR);

        graphQlTester
                .document(
                        """
                        mutation {
                            deleteUser(userId: 20)
                        }
                        """)
                .execute()
                .errors()
                .expect(error -> error.getErrorType() == ErrorType.FORBIDDEN)
                .verify();
    }
}
