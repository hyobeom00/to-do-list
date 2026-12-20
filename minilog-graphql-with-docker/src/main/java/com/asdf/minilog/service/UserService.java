package com.asdf.minilog.service;

import com.asdf.minilog.dto.UserRequestDto;
import com.asdf.minilog.dto.UserResponseDto;
import com.asdf.minilog.entity.Role;
import com.asdf.minilog.entity.User;
import com.asdf.minilog.exception.NotAuthorizedException;
import com.asdf.minilog.exception.UserNotFoundException;
import com.asdf.minilog.repository.FollowRepository;
import com.asdf.minilog.repository.RefreshTokenRepository;
import com.asdf.minilog.repository.UserRepository;
import com.asdf.minilog.security.MinilogUserDetails;
import com.asdf.minilog.util.EntityDtoMapper;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional // 기본적으로 클래스 내 모든 메서드에 트랜잭션을 적용하여 데이터 변경 작업이 안전하게 이뤄지도록 보장하며, 예외 발생 시 자동으로 롤백을 수행
public class UserService {
    private final UserRepository userRepository;
    private final FollowRepository followRepository;
    private final RefreshTokenRepository refreshTokenRepository;
    private final PasswordEncoder passwordEncoder;

    @Autowired
    public UserService(
            UserRepository userRepository,
            FollowRepository followRepository,
            RefreshTokenRepository refreshTokenRepository,
            PasswordEncoder passwordEncoder) {
        this.userRepository = userRepository;
        this.followRepository = followRepository;
        this.refreshTokenRepository = refreshTokenRepository;
        this.passwordEncoder = passwordEncoder;
    }

    @Transactional(readOnly = true) // 읽기 연산을 위한 성능 최적화와 데이터 무결성 보장을 위해 명시
    public List<UserResponseDto> getUsers() {
        return userRepository.findAll().stream()
                .map(EntityDtoMapper::toDto)
                .collect(Collectors.toList());
    }

    @Transactional(
            readOnly =
                    true) // 쓰기 잠금을 생략하여 리소스를 절약하고 조회 성능을 높일 수 있고, 트랜잭션이 종료될 때 변경 내용을 커밋하지 않도록 처리하여,
    // 원치 않는 데이터 변경을 방지할 수 있다.
    public Optional<UserResponseDto> getUserById(Long userId) {
        return userRepository.findById(userId).map(EntityDtoMapper::toDto);
    }

    public UserResponseDto createUser(UserRequestDto userRequestDto) {
        if (userRepository.findByUsername(userRequestDto.getUsername()).isPresent()) {
            throw new IllegalArgumentException("이미 존재하는 사용자 이름입니다.");
        }

        // 일반 회원가입 시에는 ROLE_AUTHOR 권한만 부여한다 (하드코딩된 admin 권한 상승 제거).
        HashSet<Role> roles = new HashSet<>();
        roles.add(Role.ROLE_AUTHOR);

        User savedUser =
                userRepository.save(
                        User.builder()
                                .username(userRequestDto.getUsername())
                                .password(passwordEncoder.encode(userRequestDto.getPassword()))
                                .roles(roles)
                                .build());
        return EntityDtoMapper.toDto(savedUser);
    }

    public UserResponseDto updateUser(
            MinilogUserDetails userDetails, Long userId, UserRequestDto userRequestDto) {
        if (!userDetails.getAuthorities().stream()
                        .anyMatch(
                                authority ->
                                        authority.getAuthority().equals(Role.ROLE_ADMIN.name()))
                && !userDetails.getId().equals(userId)) {
            throw new NotAuthorizedException("권한이 없습니다.");
        }

        User user =
                userRepository
                        .findById(userId)
                        .orElseThrow(
                                () ->
                                        new UserNotFoundException(
                                                String.format(
                                                        "해당 아이디(%d)를 가진 사용자를 찾을 수 없습니다.", userId)));
        if (!user.getUsername().equals(userRequestDto.getUsername())
                && userRepository.findByUsername(userRequestDto.getUsername()).isPresent()) {
            throw new IllegalArgumentException("이미 존재하는 사용자 이름입니다.");
        }

        user.setUsername(userRequestDto.getUsername());
        user.setPassword(passwordEncoder.encode(userRequestDto.getPassword()));

        var updatedUser = userRepository.save(user);
        return EntityDtoMapper.toDto(updatedUser);
    }

    public void deleteUser(Long userId) {
        User user =
                userRepository
                        .findById(userId)
                        .orElseThrow(
                                () ->
                                        new UserNotFoundException(
                                                String.format(
                                                        "해당 아이디(%d)를 가진 사용자를 찾을 수 없습니다.", userId)));
        refreshTokenRepository.deleteByUserId(user.getId());
        followRepository.deleteByFollowerIdOrFolloweeId(user.getId(), user.getId());
        userRepository.deleteById(user.getId());
    }

    public UserResponseDto getUserByUsername(String username) {
        return userRepository
                .findByUsername(username)
                .map(EntityDtoMapper::toDto)
                .orElseThrow(
                        () ->
                                new UserNotFoundException(
                                        String.format("해당 이름(%s)을 가진 사용자를 찾을 수 없습니다.", username)));
    }
}
