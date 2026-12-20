package com.asdf.minilog.security.oauth2;

import java.util.Map;
import org.springframework.security.oauth2.core.OAuth2AuthenticationException;
import org.springframework.security.oauth2.core.OAuth2Error;

/**
 * OAuth2 제공자(registrationId: google, kakao, naver)에 따라 알맞은 {@link OAuth2UserInfo} 구현체를 반환하는 팩토리.
 *
 * <p>제공자별 사용자 정보 JSON 구조 차이:
 *
 * <ul>
 *   <li>Google(표준 OIDC): 최상위 {@code sub}, {@code email}, {@code name}
 *   <li>Kakao(비표준): 최상위 {@code id}, 중첩 {@code kakao_account.email}, {@code
 *       kakao_account.profile.nickname}
 *   <li>Naver(비표준): {@code response} 객체 내부에 {@code id}, {@code email}, {@code name} 래핑
 * </ul>
 */
public class OAuth2UserInfoFactory {
    private OAuth2UserInfoFactory() {}

    public static OAuth2UserInfo of(String registrationId, Map<String, Object> attributes) {
        if (registrationId == null) {
            throw new OAuth2AuthenticationException(
                    new OAuth2Error("invalid_provider"), "OAuth2 제공자 식별자가 비어 있습니다.");
        }
        return switch (registrationId.toLowerCase()) {
            case "google" -> new GoogleOAuth2UserInfo(attributes);
            case "kakao" -> new KakaoOAuth2UserInfo(attributes);
            case "naver" -> new NaverOAuth2UserInfo(attributes);
            default ->
                    throw new OAuth2AuthenticationException(
                            new OAuth2Error("unsupported_provider"),
                            "지원하지 않는 OAuth2 제공자입니다: " + registrationId);
        };
    }
}
