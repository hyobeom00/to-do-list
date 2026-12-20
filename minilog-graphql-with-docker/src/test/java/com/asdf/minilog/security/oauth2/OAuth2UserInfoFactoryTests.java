package com.asdf.minilog.security.oauth2;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.core.OAuth2AuthenticationException;

// 구글·카카오·네이버 OAuth2 응답 속성 파싱 로직을 검증하는 단위 테스트
class OAuth2UserInfoFactoryTests {

    @Test
    void testGoogleUserInfoParsing() {
        Map<String, Object> attrs =
                Map.of("sub", "google-123", "email", "alice@gmail.com", "name", "Alice");

        OAuth2UserInfo info = OAuth2UserInfoFactory.of("google", attrs);

        assertThat(info.getProvider()).isEqualTo("google");
        assertThat(info.getProviderId()).isEqualTo("google-123");
        assertThat(info.getEmail()).isEqualTo("alice@gmail.com");
        assertThat(info.getName()).isEqualTo("Alice");
    }

    @Test
    void testKakaoUserInfoParsing() {
        Map<String, Object> attrs =
                Map.of(
                        "id",
                        987654321L,
                        "kakao_account",
                        Map.of("email", "bob@kakao.com", "profile", Map.of("nickname", "밥")));

        OAuth2UserInfo info = OAuth2UserInfoFactory.of("kakao", attrs);

        assertThat(info.getProvider()).isEqualTo("kakao");
        assertThat(info.getProviderId()).isEqualTo("987654321");
        assertThat(info.getEmail()).isEqualTo("bob@kakao.com");
        assertThat(info.getName()).isEqualTo("밥");
    }

    @Test
    void testNaverUserInfoParsing() {
        Map<String, Object> attrs =
                Map.of(
                        "resultcode",
                        "00",
                        "response",
                        Map.of("id", "naver-abc", "email", "carol@naver.com", "name", "캐롤"));

        OAuth2UserInfo info = OAuth2UserInfoFactory.of("naver", attrs);

        assertThat(info.getProvider()).isEqualTo("naver");
        assertThat(info.getProviderId()).isEqualTo("naver-abc");
        assertThat(info.getEmail()).isEqualTo("carol@naver.com");
        assertThat(info.getName()).isEqualTo("캐롤");
    }

    @Test
    void testUnsupportedProviderThrowsException() {
        assertThatThrownBy(() -> OAuth2UserInfoFactory.of("github", Map.of()))
                .isInstanceOf(OAuth2AuthenticationException.class);
    }
}
