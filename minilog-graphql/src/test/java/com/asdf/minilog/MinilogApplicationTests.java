package com.asdf.minilog;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.MySQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

// 전체 스프링 애플리케이션 컨텍스트가 정상 기동되는지 검증하는 통합 테스트
// @Testcontainers: 로컬 MySQL이나 .env 파일 없이도 Docker로 테스트용 MySQL 컨테이너를 자동 실행·종료
@SpringBootTest
@Testcontainers
class MinilogApplicationTests {

    // 테스트 전용 MySQL 8.0.32 컨테이너 정의 (클래스 내 모든 테스트에서 공유)
    @Container
    static MySQLContainer<?> mysql =
            new MySQLContainer<>("mysql:8.0.32")
                    .withDatabaseName("minilog_test_db")
                    .withUsername("test_user")
                    .withPassword("test_password");

    // 실행된 Testcontainers MySQL의 동적 포트/접속 정보와 테스트 전용 JWT 시크릿 주입
    // (로컬 .env 파일 없이도 CI 및 독립 환경에서 컨텍스트가 정상 로드되도록 보장)
    @DynamicPropertySource
    static void configureProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", mysql::getJdbcUrl);
        registry.add("spring.datasource.username", mysql::getUsername);
        registry.add("spring.datasource.password", mysql::getPassword);
        registry.add(
                "jwt.secret",
                () -> "dGVzdC1qd3Qtc2VjcmV0LWtleS1mb3ItbWluaWxvZy10ZXN0cy0xMjM0NTY3ODkw");
    }

    // 애플리케이션 컨텍스트, JPA 엔티티 매핑, 빈 주입이 오류 없이 로드되는지 확인
    @Test
    void contextLoads() {}
}
