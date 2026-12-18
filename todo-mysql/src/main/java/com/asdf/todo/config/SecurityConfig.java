package com.asdf.todo.config;

import java.util.List;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.provisioning.InMemoryUserDetailsManager;
import org.springframework.security.web.SecurityFilterChain;

// 이 클래스를 Spring 설정으로 등록하고, todo.auth 설정을 TodoAuthProperties에 바인딩한다.
@Configuration
@EnableConfigurationProperties(TodoAuthProperties.class)
public class SecurityConfig {
    @Value("${springdoc.swagger-ui.enabled:true}")
    private boolean swaggerUiEnabled;

    // 요청별 인증·인가 규칙과 HTTP Basic 인증(Stateless)을 설정한다.
    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        return http.sessionManagement(
                        session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(
                        requests -> {
                            requests.requestMatchers("/api/todos/v2/**").hasRole("USER");
                            if (swaggerUiEnabled) {
                                requests.requestMatchers("/swagger-ui/**", "/v3/api-docs/**")
                                        .authenticated();
                            }
                            requests.anyRequest().authenticated();
                        })
                // 클라이언트가 HTTP Basic 방식으로 사용자명과 비밀번호를 보내도록 한다.
                .httpBasic(Customizer.withDefaults())
                .build();
    }

    // 설정된 비밀번호를 사용자 저장소에 넣기 전에 해시하는 BCrypt 인코더를 제공한다.
    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    // 설정 파일의 사용자 목록으로 인증에 사용할 계정 저장소를 만든다.
    @Bean
    public UserDetailsService userDetailsService(
            TodoAuthProperties authProperties, PasswordEncoder passwordEncoder) {
        List<UserDetails> users =
                authProperties.getUsers().stream()
                        .map(
                                user -> {
                                    // 사용자명이나 비밀번호가 비어 있으면 잘못된 설정이므로 시작을 중단한다.
                                    if (user.getUsername() == null
                                            || user.getUsername().isBlank()
                                            || user.getPassword() == null
                                            || user.getPassword().isBlank()) {
                                        throw new IllegalStateException(
                                                "TODO authentication usernames and passwords must"
                                                        + " be configured");
                                    }
                                    // 계정에 USER 역할을 부여하고, 평문 비밀번호 대신 BCrypt 해시를 저장한다.
                                    return User.withUsername(user.getUsername())
                                            .password(passwordEncoder.encode(user.getPassword()))
                                            .roles("USER")
                                            .build();
                                })
                        .toList();
        // 계정이 하나도 없으면 인증 구성을 완료할 수 없으므로 시작을 중단한다.
        if (users.isEmpty()) {
            throw new IllegalStateException(
                    "At least one TODO authentication user must be configured");
        }
        // 계정은 애플리케이션 메모리에만 보관되며, 재시작하면 설정에서 다시 생성된다.
        return new InMemoryUserDetailsManager(users.toArray(UserDetails[]::new));
    }
}
