package com.asdf.minilog.repository;

import com.asdf.minilog.entity.User;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface UserRepository extends JpaRepository<User, Long> {
    Optional<User> findByUsername(String username);

    // OAuth2 소셜 로그인 시 (제공자, 제공자 고유 ID)로 기존 가입 사용자 조회
    Optional<User> findByProviderAndProviderId(String provider, String providerId);
}
