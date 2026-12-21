# 리팩터링 및 보안·최신화 학습 로드맵

교재 공식 저장소([sean-lab/eog-springboot3-public](https://github.com/sean-lab/eog-springboot3-public)) 전체 모듈과 현재 `todo-mysql` 구현을 비교해 정리한 **후속 리팩터링 및 실무 보안 학습 백로그**입니다.

> 교재 다음 파트(`minilog-*`) 진도를 우선 진행하고, 단계가 마무리될 때 아래 항목을 하나씩 리팩터링 과제로 꺼내 적용하는 용도로 관리합니다. 이미 완료한 `minilog-*` 보안·JPA·데이터 무결성 보강 상세 내역은 [docs/minilog-security-and-integrity.md](minilog-security-and-integrity.md)를 참고하세요.

## 1. 교재 저장소 전체 로드맵 (`sean-lab/eog-springboot3-public`)

| 순서 | 모듈 | 핵심 학습 주제 | 진행 상태 |
|---|---|---|---|
| 1 | `todo-in-memory` | REST CRUD, Swagger(OpenAPI), `@WebMvcTest` / 단위 테스트 | 완료 |
| 2 | `todo-mysql` | Spring Data JPA, MySQL, DTO/Mapper, `@Transactional`, Testcontainers | 완료 (보안·테스트 선행 보강) |
| 3 | `minilog-jpa` | 다중 엔티티(`User`, `Article`, `Follow`), 피드 조회, `GlobalExceptionHandler` | 완료 (시크릿 분리·테스트 보강) |
| 4 | `minilog-jpa-with-auth` | Spring Security + JWT(`jjwt`), `Role`(`ADMIN`/`AUTHOR`), OAuth2(Google·Kakao·Naver) | 완료 (시크릿 분리·`jjwt 0.12.6`·Refresh Token/로그아웃·OAuth2 Stateless·테스트 93개 통과) |
| 5 | `minilog-graphql` | Spring for GraphQL (`schema.graphqls`, Query/Mutation, GraphiQL) | 완료 (레거시 의존성 제거·Refresh Token/로그아웃·OAuth2 Stateless·테스트 108개 통과) |
| 6 | `minilog-graphql-with-docker` | 프로파일 분리(`dev`/`prod`), 멀티 스테이지 + non-root `Dockerfile`, `docker-compose.yml`, Flyway·Actuator | 완료 (Spring Boot `3.5.16`·테스트 108개 + Docker 빌드 + AWS EC2(방안 A) 실전 배포 검증 완료) |

## 2. 교재 대비 선행 개선 완료 항목 (`todo-mysql`)

- [x] **DB 시크릿 분리**: `application.properties`의 평문 비밀번호(`dev_password`) 제거 → `.env` / [`.env.example`](../todo-mysql/.env.example) + [`.gitignore`](../todo-mysql/.gitignore) 분리
- [x] **API 인증 선행 적용**: [`SecurityConfig`](../todo-mysql/src/main/java/com/asdf/todo/config/SecurityConfig.java), [`TodoAuthProperties`](../todo-mysql/src/main/java/com/asdf/todo/config/TodoAuthProperties.java) 추가 (HTTP Basic, BCrypt, `ROLE_USER`, 계정 누락 시 기동 차단)
- [x] **의존성 최신화 일부**: 구버전 `mysql-connector-java` 제거 → Spring Boot 관리 `com.mysql:mysql-connector-j`, Testcontainers `1.20.1` → `1.21.4`
- [x] **테스트 보강**:
  - [`TodoControllerTests`](../todo-mysql/src/test/java/com/asdf/todo/controller/TodoControllerTests.java): 401 미인증, 404 NotFound, CSRF(`.with(csrf())`), `verify()` 검증 추가
  - [`TodoServiceTests`](../todo-mysql/src/test/java/com/asdf/todo/service/TodoServiceTests.java): `new TodoService(...)` 덮어쓰기 제거(교재 코드 주석 보존), `testFindByIdNotFound()` 추가
  - [`TodoApplicationTests`](../todo-mysql/src/test/java/com/asdf/todo/TodoApplicationTests.java): Testcontainers + 테스트 전용 인증 프로퍼티로 독립 실행 구성
- [x] **Git 협업 프로세스**: Conventional Commits, Spotless(AOSP), `main` Ruleset, `dev → main` PR 릴리스 흐름 정립

## 3. `todo-mysql` 후속 리팩터링 백로그

### 3-1. 의존성 및 보안 패치 최신화
- [x] **Spring Boot 버전 업그레이드**: 초기 5개 모듈(`todo-in-memory`~`minilog-graphql`)을 Spring Boot `3.3.1` → **`3.5.16`**(3.5.x 최종 OSS 보안 패치 버전) + 호환 `springdoc-openapi-starter-webmvc-ui:2.10.2`로 일괄 업그레이드한 뒤, 6단계 `minilog-graphql-with-docker`까지 동일 버전으로 확장 완료 (`minilog-graphql`·`minilog-graphql-with-docker`는 BOM 관리 `graphql-java` + `extended-scalars:24.0` 정렬, `todo-mysql` `@MockBean` → `@MockitoBean` 전환)
- [x] **Lombok 스코프 정리**: [`build.gradle`](../todo-mysql/build.gradle)의 `implementation 'org.projectlombok:lombok'` → `compileOnly`/`testCompileOnly`로 변경 및 `test` 태스크/`spotlessCheck` 순서 교정 완료

### 3-2. 입력값 검증 및 전역 예외 처리
- [x] **Bean Validation 도입**: `spring-boot-starter-validation` 추가 후 [`TodoRequestDto`](../todo-mysql/src/main/java/com/asdf/todo/dto/TodoRequestDto.java) `@NotBlank` + 컨트롤러 `@Valid` 전환 완료
- [x] **전역 예외 처리(`@RestControllerAdvice`)**: [`GlobalExceptionHandler`](../todo-mysql/src/main/java/com/asdf/todo/exception/GlobalExceptionHandler.java)에 Spring Boot 3 표준 `ProblemDetail`(RFC 7807) 기반 에러 응답 적용 완료

### 3-3. JPA · 객체지향 · 트랜잭션 개선
- [x] **엔티티 `@Data` 제거**: [`Todo`](../todo-mysql/src/main/java/com/asdf/todo/entity/Todo.java)에서 `@Data` 제거 → `@Getter`, `@NoArgsConstructor(access = AccessLevel.PROTECTED)`, `@EqualsAndHashCode(of = "id")`, 명시적 도메인 변경 메서드(`update(...)`)로 캡슐화 완료
- [x] **생성자 의존성 주입 통일**: [`TodoController`](../todo-mysql/src/main/java/com/asdf/todo/controller/TodoController.java)의 `@Autowired private TodoService todoService;` → `private final TodoService` 생성자 주입으로 변경 완료
- [x] **Dirty Checking 기반 수정 로직**: [`TodoService.update()`](../todo-mysql/src/main/java/com/asdf/todo/service/TodoService.java)에서 `findById()` → `todo.update(...)` 변경 감지 기반으로 전환 완료
- [x] **DB 스키마 마이그레이션 도입**: [`application.properties`](../todo-mysql/src/main/resources/application.properties)의 `spring.jpa.hibernate.ddl-auto=update`를 `validate` + **Flyway**(`flyway-core`, `flyway-mysql`, `db/migration/V1__create_todo_table.sql`) 버전 관리로 전환 완료

### 3-4. REST API 보안 및 CI/CD 보강
- [x] **Stateless REST 보안 정책 점검**: [`SecurityConfig`](../todo-mysql/src/main/java/com/asdf/todo/config/SecurityConfig.java)에 `SessionCreationPolicy.STATELESS` 및 `application-prod.properties` 기반 Swagger UI 운영 노출 차단 적용 완료
- [x] **GitHub Actions CI 확장**: [`.github/workflows/ci.yml`](../.github/workflows/ci.yml)에 `todo-mysql`의 `./gradlew check --no-daemon` 작업 추가 (Testcontainers + Docker 기반 자동 통합 테스트)

## 4. 향후 `minilog-*` 단계별 주의·보안 체크포인트

교재 후반부 예제 코드(`minilog-jpa`, `minilog-jpa-with-auth`, `minilog-graphql`, `minilog-graphql-with-docker`)를 학습할 때 **그대로 복사하지 않고 반드시 개선해야 할 항목**입니다.

- [x] **시크릿·인프라 주소 하드코딩 금지** (4단계 `minilog-jpa-with-auth`에서 최초 도입 → 5단계 `minilog-graphql` → 6단계 `minilog-graphql-with-docker`까지 전 모듈 확장 완료)
  - 교재 `application.properties`의 `jwt.secret` 평문 키와 `dev_password`, `application-prod.properties`의 AWS RDS 호스트 하드코딩 제거 → `.env` / 환경변수 주입 + 충분한 길이의 무작위 시크릿 키 사용
  - **시크릿 관리 진행 방침 (`minilog-jpa-with-auth` 적용 완료)**:
    - **로컬 개발**: `.env`(Git 제외) + `.env.example`(공개 템플릿) + `spring.config.import=optional:file:.env[.properties]` (`${DB_PASSWORD}`, `${JWT_SECRET}`)
    - **배포·운영**: 코드 수정 없이 **GitHub Actions Secrets / OS 환경 변수 주입** 또는 **AWS SSM Parameter Store (Standard, 무료)** 로 전환 (엔터프라이즈 환경에서는 AWS Secrets Manager, Azure Key Vault, HSM 등과 연동 가능한 구조 유지)
- [x] **JWT 라이브러리(`jjwt`) 최신화 및 토큰 전략 보완** (`minilog-jpa-with-auth`, `minilog-graphql`)
  - [x] `minilog-jpa-with-auth/build.gradle`에 `spring-boot-starter-security` 및 `jjwt 0.12.6`(`jjwt-api`, `jjwt-impl`, `jjwt-jackson`) 적용 및 [`JwtUtil`](../minilog-jpa-with-auth/src/main/java/com/asdf/minilog/security/JwtUtil.java)을 `0.12.6` API(`Jwts.parser().verifyWith(...)`, `Keys.hmacShaKeyFor(...)`, `Jwts.SIG.HS256`)로 구현 완료
  - [x] Access Token 30분 단축 + `jti` 부여, Refresh Token(SHA-256 해시 DB 저장, 7일, Rotation) 발급·재발급(`POST /api/v2/auth/refresh`), 로그아웃(`POST /api/v2/auth/logout`) 시 Refresh Token 폐기 및 Access Token `jti` 블랙리스트 즉시 차단 구현 완료
  - [x] [`JwtRequestFilter`](../minilog-jpa-with-auth/src/main/java/com/asdf/minilog/security/JwtRequestFilter.java) 예외 처리 보강: `JwtException`(위변조/만료/형식 오류)·`IllegalArgumentException`·`UsernameNotFoundException` 명시 처리 및 생성자 주입(`private final`) 전환 완료 (`minilog-jpa-with-auth`, `minilog-graphql`)
- [x] **인가(Authorization)·권한 상승·보안 리팩터링 백로그** (`minilog-jpa-with-auth`, `minilog-graphql`)
  - [x] `GET /api/v2/user/{userId}` 무인증 허용 제거(인증 필수 유지), `POST /api/v2/user`만 `permitAll()` 적용 및 [`GlobalExceptionHandler`](../minilog-jpa-with-auth/src/main/java/com/asdf/minilog/exception/GlobalExceptionHandler.java)에 `NotAuthorizedException`/`AccessDeniedException` → `403 Forbidden` 매핑 추가
  - [x] **`admin` 하드코딩 권한 부여 제거 (보안 취약점)**: [`UserService.createUser()`](../minilog-jpa-with-auth/src/main/java/com/asdf/minilog/service/UserService.java)에서 `username.equals("admin")` 자동 `ROLE_ADMIN` 부여 제거 완료
  - [x] **엔티티 내 `static PasswordEncoder` 제거**: [`User`](../minilog-jpa-with-auth/src/main/java/com/asdf/minilog/entity/User.java)의 자체 `BCryptPasswordEncoder` 제거 후 `PasswordEncoder` 빈을 [`UserService`](../minilog-jpa-with-auth/src/main/java/com/asdf/minilog/service/UserService.java)·[`CustomOAuth2UserService`](../minilog-jpa-with-auth/src/main/java/com/asdf/minilog/security/oauth2/CustomOAuth2UserService.java)에 주입하도록 단일화 완료
  - [x] **IDOR / 과도한 조회 권한 차단**: `GET /api/v2/user` 및 GraphQL `getUsers`에 `@PreAuthorize("hasRole('ADMIN')")` 적용, `GET /api/v2/feed` 및 GraphQL `getFeedList`를 `@AuthenticationPrincipal`/`SecurityContextHolder` 기반 본인 피드 조회로 전환 완료 (`minilog-jpa-with-auth`, `minilog-graphql`)
  - [x] **입력값 검증(`@Valid`) 도입**: `minilog-jpa`, `minilog-jpa-with-auth`, `minilog-graphql` 요청 DTO에 Jakarta Bean Validation(`@NotBlank`/`@NotNull`) + `@Valid` + `GlobalExceptionHandler` 400 처리 적용 완료
  - [x] **Swagger UI 운영 노출 차단**: `application-prod.properties` 추가 및 [`SecurityConfig`](../minilog-jpa-with-auth/src/main/java/com/asdf/minilog/config/SecurityConfig.java)에서 `springdoc.swagger-ui.enabled` 기반 조건부 `permitAll()` 적용 완료
  - [x] **보안 단위 테스트 확장**: `AuthenticationControllerTests`, `JwtUtilTests`, `JwtRequestFilterTests`, `OAuth2AuthenticationFailureHandlerTests` 추가 완료 (`minilog-jpa-with-auth`, `minilog-graphql`)
  - [x] **GitHub Actions CI 확장**: [`.github/workflows/ci.yml`](../.github/workflows/ci.yml)에 `minilog-jpa-with-auth`, `minilog-graphql`, `minilog-graphql-with-docker`의 `./gradlew check --no-daemon` 작업 추가
  - [x] **OAuth2 쿠키 기반 `STATELESS` 전환**: [`HttpCookieOAuth2AuthorizationRequestRepository`](../minilog-jpa-with-auth/src/main/java/com/asdf/minilog/security/oauth2/HttpCookieOAuth2AuthorizationRequestRepository.java)(JSON + HMAC-SHA256 서명 HttpOnly 쿠키) 도입 및 [`SecurityConfig`](../minilog-jpa-with-auth/src/main/java/com/asdf/minilog/config/SecurityConfig.java) `SessionCreationPolicy.STATELESS` 전환 완료 (`minilog-jpa-with-auth`, `minilog-graphql`)
  - [x] **JPA 엔티티·예외·데이터 무결성 보강** (`minilog-jpa`, `minilog-jpa-with-auth`, `minilog-graphql` 공통):
    - 양방향 엔티티(`User`, `Article`, `Follow`)의 Lombok `@Data` 제거 (`@Getter`/`@Setter`/`@EqualsAndHashCode(of = "id")`/`@ToString(exclude = ...)` 적용)
    - `Follow` 연관 `User` 삭제 시 `Follow` 선삭제 처리, 중복 팔로우 및 `updateUser` 중복 `username` 사전 검증(400) 추가
    - `GlobalExceptionHandler`의 `AccessDeniedException` 403 처리 및 500 내부 예외 메시지 은닉 적용
- [x] **프로덕션 노출 설정 분리** (`minilog-jpa`, `minilog-jpa-with-auth`, `minilog-graphql`, `minilog-graphql-with-docker` 전체 완료)
  - `application-dev.properties` / `application-prod.properties`로 `spring.graphql.graphiql.enabled=false`, `spring.jpa.hibernate.ddl-auto=validate`, `spring.jpa.show-sql=false`, `springdoc.swagger-ui.enabled=false` 격리 완료
- [x] **GraphQL 의존성 충돌 제거** (`minilog-graphql`, `minilog-graphql-with-docker`)
  - `spring-boot-starter-graphql`과 구버전 `com.graphql-java-kickstart:11.1.0` 혼용 제거 및 Spring Boot 공식 GraphQL 스타터 기준으로 정리 완료
- [x] **Docker 이미지 보안·경량화** (`minilog-graphql-with-docker`)
  - 지원 종료된 `FROM openjdk:21-jdk-slim` + `root` 실행 대신 `eclipse-temurin:21-jdk-alpine` → `eclipse-temurin:21-jre-alpine` 기반 **멀티 스테이지 빌드 + non-root 유저(`appuser`)** `Dockerfile`, `.dockerignore`, `docker-compose.yml` 구현 및 검증 완료

## 5. AWS 클라우드 배포 및 후속 실전 백로그

### 5-1. 단계별 진화 비교 (교재 초안 → 로컬 Docker → AWS EC2 실전)

구버전 설정을 단순히 지우지 않고, **왜 바뀌었는지** 과정을 비교할 수 있도록 핵심 변화를 정리했습니다.

| 영역 | 이전 단계 (교재 초안 / 로컬 Docker) | 현재 상태 (AWS 운영 준비 & EC2 실전) | 바뀐 이유 (학습 포인트) |
|---|---|---|---|
| **DB 스키마 관리** | `ddl-auto=update` (Hibernate 자동 변경) | **Flyway**(`V1__init_minilog_schema.sql`) + `ddl-auto=validate` | 운영 DB에서 의도치 않은 테이블/컬럼 변경 사고를 막고 SQL 변경 이력을 버전 관리 |
| **서버 상태 확인** | 헬스체크 전용 경로 없음 | **Actuator** (`/actuator/health`만 `permitAll()`, `/actuator`는 `401`) | 로드밸런서·App Runner가 앱 생존 여부를 자동 감지하되 내부 정보 노출은 차단 |
| **프록시/HTTPS 헤더** | 기본 설정 (직접 HTTP 수신 가정) | `server.forward-headers-strategy=framework` | AWS ALB/App Runner 뒤에서 `X-Forwarded-Proto`를 인식해 OAuth2 콜백이 `https://`로 생성되도록 보장 |
| **CORS 정책** | 로컬 테스트 위주 고정/미분리 | `CORS_ALLOWED_ORIGINS` 환경 변수 주입 | 프론트엔드 도메인이 환경(로컬/운영)마다 달라도 코드 수정 없이 허용 출처 제어 |
| **MySQL 포트 노출** | `docker-compose.yml`에 `3307:3306` (`0.0.0.0` 전체 바인딩) | `127.0.0.1:3307:3306` 로컬호스트 전용 바인딩 *(저장소 반영 완료)* | DB 포트가 외부 인터넷에 노출되지 않도록 로컬호스트 전용으로 이중 차단 |
| **컨테이너 자동 복구** | `restart` 정책 미설정 (재부팅·장애 시 중지 상태 유지) | `mysql`·`app` 모두 `restart: unless-stopped` 적용 | EC2 재시작이나 일시적 프로세스 종료 시 수동 개입 없이 서비스 자동 복구 |
| **시크릿 생성·적용** | `.env.example` 예시값 복사 후 수동 수정 | `openssl rand -base64 32` + `chmod 600 .env` + `docker compose up -d` | 예시 문자열의 하이픈(`-`)으로 인한 Base64 오류 방지 및 컨테이너 재생성으로 새 환경 변수 주입 |

### 5-2. 완료 항목 및 남은 할 일

- [x] **AWS 운영 준비 4종 적용 (`minilog-graphql-with-docker`)**
  - Flyway(`V1__init_minilog_schema.sql`, `ddl-auto=validate`), Spring Boot Actuator(`/actuator/health` `permitAll()`), `server.forward-headers-strategy=framework`, `CORS_ALLOWED_ORIGINS` 설정 완료
- [x] **방안 A: AWS EC2(Ubuntu) + Docker Compose 실전 배포 & 보안 경계 검증**
  - 외부 PC에서 `/actuator/health`(`200 UP`), `/actuator`(`401`), `/graphql` 무토큰(`401`) 확인 및 실전 트러블슈팅 기록([8편](learning-guide/08-ec2-deployment-troubleshooting.md)) 작성 완료
- [x] **`minilog-graphql-with-docker/docker-compose.yml` 보안 보강 반영**
  - MySQL 포트를 로컬호스트 전용(`127.0.0.1:3307:3306`)으로 제한하고 `restart: unless-stopped` 재시작 정책 추가 완료
- [ ] **EC2 실동작 API 통합 시나리오 테스트**
  - 배포된 EC2 서버에서 실제 회원가입(`POST /api/v2/user`) → 로그인(`POST /api/v2/auth/login`, JWT 발급) → 인증된 GraphQL Mutation/Query(`/graphql`) E2E 검증
- [ ] **방안 B: 관리형 AWS 아키텍처 배포 및 방안 A 리소스 정리**
  - ECR 이미지 푸시 → RDS MySQL 8.4 LTS → SSM Parameter Store 시크릿 주입 → App Runner 자동 HTTPS 배포 진행
  - 방안 A 테스트 종료 후 비용 방지를 위해 EC2 인스턴스 종료(Terminate) 및 볼륨·보안 그룹·키 페어 정리 완료 확인
