package com.asdf.minilog.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verify;

import com.asdf.minilog.dto.UserRequestDto;
import com.asdf.minilog.dto.UserResponseDto;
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

// 스프링 컨텍스트 없이 Mockito로 UserService의 순수 비즈니스 로직만 빠르게 검증하는 단위 테스트
@ExtendWith(MockitoExtension.class)
class UserServiceTests {

    @Mock private UserRepository userRepository; // 가짜 Repository
    @Mock private FollowRepository followRepository;
    @InjectMocks private UserService userService; // 가짜 Repository가 주입된 테스트 대상 서비스

    // 전체 사용자 목록 조회 시 엔티티 목록이 DTO 목록으로 정상 변환되는지 검증
    @Test
    void testGetUsers() {
        given(userRepository.findAll())
                .willReturn(
                        List.of(
                                User.builder().id(1L).username("alice").password("pw1").build(),
                                User.builder().id(2L).username("bob").password("pw2").build()));

        List<UserResponseDto> result = userService.getUsers();

        assertThat(result).hasSize(2);
        assertThat(result.get(0).getUsername()).isEqualTo("alice");
        assertThat(result.get(1).getUsername()).isEqualTo("bob");
    }

    // ID로 사용자 단건 조회 시 존재하면 Optional에 DTO를 담아 반환하는지 검증
    @Test
    void testGetUserByIdFound() {
        User user = User.builder().id(1L).username("alice").password("pw1").build();
        given(userRepository.findById(1L)).willReturn(Optional.of(user));

        Optional<UserResponseDto> result = userService.getUserById(1L);

        assertThat(result).isPresent();
        assertThat(result.get().getId()).isEqualTo(1L);
        assertThat(result.get().getUsername()).isEqualTo("alice");
    }

    // 존재하지 않는 ID 조회 시 빈 Optional 반환 검증
    @Test
    void testGetUserByIdNotFound() {
        given(userRepository.findById(99L)).willReturn(Optional.empty());

        Optional<UserResponseDto> result = userService.getUserById(99L);

        assertThat(result).isEmpty();
    }

    // 중복되지 않은 사용자명으로 회원가입 시 저장 후 DTO 반환 검증
    @Test
    void testCreateUserSuccess() {
        UserRequestDto request = UserRequestDto.builder().username("alice").password("pw1").build();
        User saved = User.builder().id(1L).username("alice").password("pw1").build();
        given(userRepository.findByUsername("alice")).willReturn(Optional.empty());
        given(userRepository.save(any(User.class))).willReturn(saved);

        UserResponseDto result = userService.createUser(request);

        assertThat(result.getId()).isEqualTo(1L);
        assertThat(result.getUsername()).isEqualTo("alice");
    }

    // 이미 존재하는 사용자명으로 생성 요청 시 IllegalArgumentException 발생 검증
    @Test
    void testCreateUserDuplicateUsernameThrowsException() {
        UserRequestDto request = UserRequestDto.builder().username("alice").password("pw1").build();
        given(userRepository.findByUsername("alice"))
                .willReturn(Optional.of(User.builder().id(1L).username("alice").build()));

        assertThatThrownBy(() -> userService.createUser(request))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("이미 존재하는 사용자 이름");
    }

    // 존재하는 사용자의 이름/비밀번호 수정 후 갱신된 DTO 반환 검증
    @Test
    void testUpdateUserSuccess() {
        User existing = User.builder().id(1L).username("alice").password("pw1").build();
        UserRequestDto request =
                UserRequestDto.builder().username("alice-new").password("pw2").build();
        given(userRepository.findById(1L)).willReturn(Optional.of(existing));
        given(userRepository.findByUsername("alice-new")).willReturn(Optional.empty());
        given(userRepository.save(existing)).willReturn(existing);

        UserResponseDto result = userService.updateUser(1L, request);

        assertThat(result.getId()).isEqualTo(1L);
        assertThat(result.getUsername()).isEqualTo("alice-new");
        assertThat(existing.getPassword()).isEqualTo("pw2");
    }

    // 수정 대상 사용자가 없을 때 UserNotFoundException 발생 검증
    @Test
    void testUpdateUserNotFoundThrowsException() {
        UserRequestDto request =
                UserRequestDto.builder().username("alice-new").password("pw2").build();
        given(userRepository.findById(99L)).willReturn(Optional.empty());

        assertThatThrownBy(() -> userService.updateUser(99L, request))
                .isInstanceOf(UserNotFoundException.class);
    }

    // 존재하는 사용자 삭제 시 repository.deleteById가 호출되는지 검증
    @Test
    void testDeleteUserSuccess() {
        User existing = User.builder().id(1L).username("alice").password("pw1").build();
        given(userRepository.findById(1L)).willReturn(Optional.of(existing));

        userService.deleteUser(1L);

        verify(followRepository).deleteByFollowerIdOrFolloweeId(1L, 1L);
        verify(userRepository).deleteById(1L);
    }

    // 삭제 대상 사용자가 없을 때 UserNotFoundException 발생 검증
    @Test
    void testDeleteUserNotFoundThrowsException() {
        given(userRepository.findById(99L)).willReturn(Optional.empty());

        assertThatThrownBy(() -> userService.deleteUser(99L))
                .isInstanceOf(UserNotFoundException.class);
    }
}
