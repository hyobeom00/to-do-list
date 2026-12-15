package com.asdf.minilog.security.oauth2;

import java.util.Map;

// 구글 OAuth2 응답 파서: 최상위 레벨에 sub, email, name 필드가 위치함
public class GoogleOAuth2UserInfo implements OAuth2UserInfo {
    private final Map<String, Object> attributes;

    public GoogleOAuth2UserInfo(Map<String, Object> attributes) {
        this.attributes = attributes;
    }

    @Override
    public String getProvider() {
        return "google";
    }

    @Override
    public String getProviderId() {
        Object sub = attributes.get("sub");
        return sub != null ? String.valueOf(sub) : null;
    }

    @Override
    public String getEmail() {
        Object email = attributes.get("email");
        return email != null ? String.valueOf(email) : null;
    }

    @Override
    public String getName() {
        Object name = attributes.get("name");
        return name != null ? String.valueOf(name) : null;
    }
}
