package com.asdf.minilog.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verify;

import com.asdf.minilog.dto.FollowResponseDto;
import com.asdf.minilog.entity.Follow;
import com.asdf.minilog.entity.User;
import com.asdf.minilog.exception.UserNotFoundException;
import com.asdf.minilog.repository.FollowRepository;
import com.asdf.minilog.repository.UserRepository;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

// Mockito 기반으로 FollowService의 팔로우/언팔로우/팔로잉 조회 로직을 검증하는 단위 테스트
@ExtendWith(MockitoExtension.class)
class FollowServiceTests {

    @Mock private FollowRepository followRepository;
    @Mock private UserRepository userRepository;
    @InjectMocks private FollowService followService;

    // 서로 다른 유효한 사용자 간 팔로우 등록 성공 시 FollowResponseDto 반환 검증
    @Test
    void testFollowSuccess() {
        User follower = User.builder().id(1L).username("alice").build();
        User followee = User.builder().id(2L).username("bob").build();
        Follow saved = Follow.builder().id(100L).follower(follower).followee(followee).build();
        given(userRepository.findById(1L)).willReturn(Optional.of(follower));
        given(userRepository.findById(2L)).willReturn(Optional.of(followee));
        given(followRepository.save(any(Follow.class))).willReturn(saved);

        FollowResponseDto result = followService.follow(1L, 2L);

        assertThat(result.getFollowerId()).isEqualTo(1L);
        assertThat(result.getFolloweeId()).isEqualTo(2L);
    }

    // 자기 자신을 팔로우하려 할 때 IllegalArgumentException 발생 검증
    @Test
    void testFollowSelfThrowsIllegalArgumentException() {
        assertThatThrownBy(() -> followService.follow(1L, 1L))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("자신을 팔로우할 수 없습니다.");
    }

    // 팔로우를 거는 사용자(follower)가 없을 때 UserNotFoundException 발생 검증
    @Test
    void testFollowFollowerNotFoundThrowsException() {
        given(userRepository.findById(1L)).willReturn(Optional.empty());

        assertThatThrownBy(() -> followService.follow(1L, 2L))
                .isInstanceOf(UserNotFoundException.class);
    }

    // 팔로우 대상 사용자(followee)가 없을 때 UserNotFoundException 발생 검증
    @Test
    void testFollowFolloweeNotFoundThrowsException() {
        User follower = User.builder().id(1L).username("alice").build();
        given(userRepository.findById(1L)).willReturn(Optional.of(follower));
        given(userRepository.findById(2L)).willReturn(Optional.empty());

        assertThatThrownBy(() -> followService.follow(1L, 2L))
                .isInstanceOf(UserNotFoundException.class);
    }

    // 기존 팔로우 관계 언팔로우 시 (followerId, followeeId)로 조회 후 삭제되는지 검증
    @Test
    void testUnfollowSuccess() {
        User follower = User.builder().id(1L).username("alice").build();
        User followee = User.builder().id(2L).username("bob").build();
        Follow follow = Follow.builder().id(100L).follower(follower).followee(followee).build();
        given(followRepository.findByFollowerIdAndFolloweeId(1L, 2L))
                .willReturn(Optional.of(follow));

        followService.unfollow(1L, 2L);

        verify(followRepository).findByFollowerIdAndFolloweeId(1L, 2L);
        verify(followRepository).delete(follow);
    }

    // 존재하지 않는 팔로우 관계 언팔로우 시 UserNotFoundException 발생 검증
    @Test
    void testUnfollowNotFoundThrowsException() {
        given(followRepository.findByFollowerIdAndFolloweeId(1L, 2L)).willReturn(Optional.empty());

        assertThatThrownBy(() -> followService.unfollow(1L, 2L))
                .isInstanceOf(UserNotFoundException.class);
    }

    // 특정 사용자의 팔로잉 목록 조회 시 DTO 리스트 반환 검증
    @Test
    void testGetFollowListSuccess() {
        User follower = User.builder().id(1L).username("alice").build();
        User followee = User.builder().id(2L).username("bob").build();
        Follow follow = Follow.builder().id(100L).follower(follower).followee(followee).build();
        given(userRepository.findById(1L)).willReturn(Optional.of(follower));
        given(followRepository.findByFollowerId(1L)).willReturn(List.of(follow));

        List<FollowResponseDto> result = followService.getFollowList(1L);

        assertThat(result).hasSize(1);
        assertThat(result.get(0).getFollowerId()).isEqualTo(1L);
        assertThat(result.get(0).getFolloweeId()).isEqualTo(2L);
    }

    // 존재하지 않는 사용자의 팔로잉 목록 조회 시 UserNotFoundException 발생 검증
    @Test
    void testGetFollowListUserNotFoundThrowsException() {
        given(userRepository.findById(99L)).willReturn(Optional.empty());

        assertThatThrownBy(() -> followService.getFollowList(99L))
                .isInstanceOf(UserNotFoundException.class);
    }
}
