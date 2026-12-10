# minilog-jpa 초기 설정 및 개선 기록

교재(『스프링 부트 개발자 온보딩 가이드』) 기본 설정 대비 `minilog-jpa`에서 선행 반영한 빌드·호환성·보안 개선 내역입니다.

## 1. Gradle 및 의존성 호환성·보안 개선 (`build.gradle`, `gradle-wrapper.properties`)

1. **Spring Boot 3.3.1 + Gradle 8.8 정렬**
   - Spring Initializr 기본 생성 버전(Spring Boot 4.2.0 / Gradle 9.9.3)을 교재 및 `todo-mysql` 기준인 Spring Boot `3.3.1` / Gradle `8.8`로 통일.
2. **Testcontainers BOM 버전 통일 (`ext['testcontainers.version'] = '1.21.4'`)**
   - 문제: Spring Boot `3.3.1` BOM이 `testcontainers`를 `1.19.8`로 관리하여, `org.testcontainers:mysql:1.21.4`의 전이 의존성(`jdbc`, `database-commons`)이 `1.19.8`로 강제 다운그레이드되는 버전 혼합 충돌 발생.
   - 해결: `ext['testcontainers.version'] = '1.21.4'`로 BOM 프로퍼티를 오버라이드하여 모든 Testcontainers 모듈을 `1.21.4`로 일관되게 해결.
3. **`commons-lang3:3.18.0` 명시**
   - `springdoc-openapi-starter-webmvc-ui:2.6.0`의 전이 의존성(`commons-lang3:3.14.0`)에 존재하는 보안 취약점(CVE-2025-48924) 대응.
4. **Lombok 스코프 분리 (`compileOnly` / `annotationProcessor` + 테스트 스코프)**
   - 메인 코드 런타임 패키징에서 Lombok을 제외(`compileOnly`)하면서, 테스트 코드에서도 `@Slf4j`·`@Builder` 등 Lombok 애노테이션을 문제없이 사용할 수 있도록 `testCompileOnly`와 `testAnnotationProcessor` 추가.
5. **`test` 태스크 설정 위치 교정**
   - `testLogging` 블록 내부에 잘못 위치했던 `outputs.upToDateWhen { false }`와 `jvmArgs '-XX:+EnableDynamicAgentLoading'`을 `tasks.named('test')` 본문으로 이동.
6. **Spotless 실행 순서 보장**
   - `build.dependsOn 'spotlessApply'` 사용 시 `./gradlew build`에서 포맷 검사(`spotlessCheck`)가 자동 포맷(`spotlessApply`)보다 먼저 실행되어 실패하는 현상을 방지하기 위해 `tasks.named('spotlessCheck') { mustRunAfter 'spotlessApply' }` 추가.

## 2. DB 시크릿 분리 (`minilog-jpa/.env`, `.env.example`, `application.properties`, `.gitignore`)

- `minilog-jpa/src/main/resources/application.properties`에서 평문 DB 비밀번호(`dev_password`)를 제거하고 `spring.config.import=optional:file:.env[.properties]` 및 환경 변수 플레이스홀더(`${DB_URL:...}`, `${DB_USERNAME:...}`, `${DB_PASSWORD}`)로 전환.
- 실제 로컬 DB 설정은 `minilog-jpa/.env`에 저장하고 `.gitignore`로 Git 추적에서 제외 (`.env`, `.env.*`, `**/application-local.properties` 제외 / `!.env.example` 예외 허용).
- 협업 및 재현용 공개 템플릿으로 `minilog-jpa/.env.example` 제공 (실제 비밀번호 기재 금지).

### 로컬 실행 전 준비
```bash
cd minilog-jpa
cp .env.example .env
# .env 파일의 DB_PASSWORD를 로컬 MySQL 비밀번호로 수정
./gradlew bootRun
```
