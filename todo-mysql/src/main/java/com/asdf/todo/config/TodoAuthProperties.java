package com.asdf.todo.config;

import java.util.ArrayList;
import java.util.List;
import org.springframework.boot.context.properties.ConfigurationProperties;

// todo.auth 접두사를 가진 설정을 이 객체에 바인딩한다.
@ConfigurationProperties(prefix = "todo.auth")
public class TodoAuthProperties {
    // 설정에서 읽어 올 인증 사용자 목록이며, 별도 설정이 없으면 빈 목록으로 시작한다.
    private List<User> users = new ArrayList<>();

    // Spring이 바인딩한 사용자 목록을 읽는다.
    public List<User> getUsers() {
        return users;
    }

    // Spring이 설정값을 사용자 목록에 주입할 때 사용한다.
    public void setUsers(List<User> users) {
        this.users = users;
    }

    // todo.auth.users[n] 항목 하나에 대응하는 사용자 설정이다.
    public static class User {
        // 로그인할 때 사용할 사용자명이다.
        private String username;
        // 로그인할 때 사용할 비밀번호이며, 인증 계정 생성 시 BCrypt로 인코딩된다.
        private String password;

        public String getUsername() {
            return username;
        }

        public void setUsername(String username) {
            this.username = username;
        }

        public String getPassword() {
            return password;
        }

        public void setPassword(String password) {
            this.password = password;
        }
    }
}
