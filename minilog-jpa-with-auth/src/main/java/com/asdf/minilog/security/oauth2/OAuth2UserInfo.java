package com.asdf.minilog.security.oauth2;

// OAuth2 제공자(구글·카카오·네이버)별로 서로 다른 사용자 정보 JSON 구조를 통일하는 인터페이스
public interface OAuth2UserInfo {
    String getProvider();

    String getProviderId();

    String getEmail();

    String getName();
}
