package com.asdf.minilog.security.oauth2;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import com.asdf.minilog.entity.Role;
import com.asdf.minilog.entity.User;
import com.asdf.minilog.repository.UserRepository;
import com.asdf.minilog.security.MinilogUserDetails;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

// CustomOAuth2UserService의 신규 소셜 회원 자동 가입 및 기존 회원 로그인 로직 검증
@ExtendWith(MockitoExtension.class)
class CustomOAuth2UserServiceTests {

    @Mock private UserRepository userRepository;
    @Spy private PasswordEncoder passwordEncoder = new BCryptPasswordEncoder();
    @InjectMocks private CustomOAuth2UserService customOAuth2UserService;

    // 최초 카카오 로그인 시 ROLE_AUTHOR 권한으로 자동 회원가입되는지 검증
    @Test
    void testProcessOAuth2UserRegistersNewKakaoUser() {
        Map<String, Object> attrs =
                Map.of(
                        "id",
                        12345L,
                        "kakao_account",
                        Map.of("email", "new@kakao.com", "profile", Map.of("nickname", "신규유저")));
        User saved =
                User.builder()
                        .id(10L)
                        .username("kakao_12345")
                        .password("encoded")
                        .provider("kakao")
                        .providerId("12345")
                        .email("new@kakao.com")
                        .roles(Set.of(Role.ROLE_AUTHOR))
                        .build();

        given(userRepository.findByProviderAndProviderId("kakao", "12345"))
                .willReturn(Optional.empty());
        given(userRepository.save(any(User.class))).willReturn(saved);

        MinilogUserDetails result = customOAuth2UserService.processOAuth2User("kakao", attrs);

        assertThat(result.getId()).isEqualTo(10L);
        assertThat(result.getUsername()).isEqualTo("kakao_12345");
        assertThat(result.getAuthorities()).extracting("authority").containsExactly("ROLE_AUTHOR");
        verify(userRepository).save(any(User.class));
    }

    // 이미 가입된 구글 사용자로 재로그인 시 새로 저장하지 않고 기존 사용자를 반환하는지 검증
    @Test
    void testProcessOAuth2UserReturnsExistingGoogleUser() {
        Map<String, Object> attrs =
                Map.of("sub", "g-999", "email", "exist@gmail.com", "name", "기존유저");
        User existing =
                User.builder()
                        .id(20L)
                        .username("google_g-999")
                        .password("encoded")
                        .provider("google")
                        .providerId("g-999")
                        .email("exist@gmail.com")
                        .roles(Set.of(Role.ROLE_AUTHOR))
                        .build();

        given(userRepository.findByProviderAndProviderId("google", "g-999"))
                .willReturn(Optional.of(existing));

        MinilogUserDetails result = customOAuth2UserService.processOAuth2User("google", attrs);

        assertThat(result.getId()).isEqualTo(20L);
        assertThat(result.getUsername()).isEqualTo("google_g-999");
        verify(userRepository, never()).save(any(User.class));
    }
}
