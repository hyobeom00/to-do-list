package com.asdf.minilog.security;

import java.util.Collection;
import java.util.Collections;
import java.util.Map;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.oauth2.core.user.OAuth2User;

// 일반 로그인(UserDetails)과 OAuth2 소셜 로그인(OAuth2User)을 하나의 인증 주체로 통합
@Data
@NoArgsConstructor
public class MinilogUserDetails implements UserDetails, OAuth2User {
    private Long id;
    private String username;
    private String password;
    private Collection<? extends GrantedAuthority> authorities;
    private Map<String, Object> attributes;

    // 일반 로그인(JWT / UserDetailsService)용 생성자
    public MinilogUserDetails(
            Long id,
            String username,
            String password,
            Collection<? extends GrantedAuthority> authorities) {
        this(id, username, password, authorities, Collections.emptyMap());
    }

    // OAuth2 소셜 로그인용 생성자
    public MinilogUserDetails(
            Long id,
            String username,
            String password,
            Collection<? extends GrantedAuthority> authorities,
            Map<String, Object> attributes) {
        this.id = id;
        this.username = username;
        this.password = password;
        this.authorities = authorities;
        this.attributes = attributes != null ? attributes : Collections.emptyMap();
    }

    @Override
    public Map<String, Object> getAttributes() {
        return attributes;
    }

    @Override
    public String getName() {
        return username;
    }
}
