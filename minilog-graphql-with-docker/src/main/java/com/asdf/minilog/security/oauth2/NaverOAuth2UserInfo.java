package com.asdf.minilog.security.oauth2;

import java.util.Collections;
import java.util.Map;

// 네이버 OAuth2 응답 파서: 실제 사용자 정보가 최상위 "response" 맵 안에 래핑되어 전달됨
public class NaverOAuth2UserInfo implements OAuth2UserInfo {
    private final Map<String, Object> response;

    @SuppressWarnings("unchecked")
    public NaverOAuth2UserInfo(Map<String, Object> attributes) {
        Object responseObj = attributes.get("response");
        if (responseObj instanceof Map<?, ?> map) {
            this.response = (Map<String, Object>) map;
        } else {
            this.response = Collections.emptyMap();
        }
    }

    @Override
    public String getProvider() {
        return "naver";
    }

    @Override
    public String getProviderId() {
        Object id = response.get("id");
        return id != null ? String.valueOf(id) : null;
    }

    @Override
    public String getEmail() {
        Object email = response.get("email");
        return email != null ? String.valueOf(email) : null;
    }

    @Override
    public String getName() {
        Object name = response.get("name");
        if (name != null) {
            return String.valueOf(name);
        }
        Object nickname = response.get("nickname");
        return nickname != null ? String.valueOf(nickname) : null;
    }
}
