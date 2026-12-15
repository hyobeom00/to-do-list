package com.asdf.minilog.security.oauth2;

import java.util.Map;

// 카카오 OAuth2 응답 파서: id는 최상위, email/nickname은 kakao_account 및 kakao_account.profile 하위에 중첩됨
public class KakaoOAuth2UserInfo implements OAuth2UserInfo {
    private final Map<String, Object> attributes;

    public KakaoOAuth2UserInfo(Map<String, Object> attributes) {
        this.attributes = attributes;
    }

    @Override
    public String getProvider() {
        return "kakao";
    }

    @Override
    public String getProviderId() {
        Object id = attributes.get("id");
        return id != null ? String.valueOf(id) : null;
    }

    @Override
    @SuppressWarnings("unchecked")
    public String getEmail() {
        Object accountObj = attributes.get("kakao_account");
        if (accountObj instanceof Map<?, ?> account) {
            Object email = account.get("email");
            return email != null ? String.valueOf(email) : null;
        }
        return null;
    }

    @Override
    @SuppressWarnings("unchecked")
    public String getName() {
        Object accountObj = attributes.get("kakao_account");
        if (accountObj instanceof Map<?, ?> account) {
            Object profileObj = account.get("profile");
            if (profileObj instanceof Map<?, ?> profile) {
                Object nickname = profile.get("nickname");
                if (nickname != null) {
                    return String.valueOf(nickname);
                }
            }
        }
        Object propertiesObj = attributes.get("properties");
        if (propertiesObj instanceof Map<?, ?> properties) {
            Object nickname = properties.get("nickname");
            if (nickname != null) {
                return String.valueOf(nickname);
            }
        }
        return null;
    }
}
