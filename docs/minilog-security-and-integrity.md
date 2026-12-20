# Minilog 보안 · JPA · 데이터 무결성 보강 기록

교재 원형(`sean-lab/eog-springboot3-public`)을 따라 `minilog-jpa`, `minilog-jpa-with-auth`, `minilog-graphql`을 구현한 뒤, **실제 실행·보안·데이터 무결성 관점에서 발견한 취약점과 버그를 개선하고 테스트로 검증한 기록**입니다.

---

## 1. 보안 · 인증 · 인가 보강 (`minilog-jpa-with-auth`, `minilog-graphql`)

### 1-1. `username == "admin"` 하드코딩 권한 상승 제거
- **문제**: `UserService.createUser()`에서 가입 요청의 `username`이 `"admin"`이면 `ROLE_ADMIN`을 자동 부여함.
- **위험**: 비인증 회원가입(`POST /api/v2/user`)을 통해 누구나 `"admin"`으로 가입해 타 사용자 삭제(`DELETE /api/v2/user/{userId}`) 등 관리자 권한을 탈취할 수 있음.
- **해결**: 일반 회원가입 시 항상 `ROLE_AUTHOR`만 부여하도록 제한함.
- **검증**: `UserServiceTests.testCreateAdminUsernameDoesNotGrantAdminRole()`.

### 1-2. `User` 엔티티 내 `static BCryptPasswordEncoder` 제거
- **문제**: `User` 엔티티가 자체 `private static PasswordEncoder`를 보유하고 `setPassword()`와 커스텀 `UserBuilder.password()` 내부에서 직접 해싱함.
- **위험**: Spring Security의 `PasswordEncoder` 빈과 분리되어 정책 일원화가 깨지며, 이미 인코딩된 비밀번호를 엔티티 생성/복원 시 전달하면 이중 해싱이 발생함.
- **해결**: 엔티티에서 `static PasswordEncoder`와 커스텀 빌더를 제거하고, `SecurityConfig`의 `PasswordEncoder` 빈을 `UserService`와 `CustomOAuth2UserService`에 생성자 주입해 서비스 계층에서만 인코딩하도록 단일화함.
- **검증**: `UserServiceTests`, `CustomOAuth2UserServiceTests`.

### 1-3. `JwtRequestFilter` 위변조·삭제 사용자 예외 처리 및 생성자 주입 전환
- **문제**: `JwtRequestFilter`가 `@Autowired` 필드 주입을 사용하고 `IllegalArgumentException`, `ExpiredJwtException`만 처리함.
- **위험**: 서명이 변조된 토큰(`SignatureException`), 형식이 깨진 토큰(`MalformedJwtException`), 탈퇴·삭제된 사용자의 토큰(`UsernameNotFoundException`)이 들어오면 필터에서 미처리 예외가 전파되어 `401 Unauthorized` 대신 `500 Internal Server Error`가 발생함.
- **해결**: `private final` 생성자 주입으로 전환하고 `JwtException`, `IllegalArgumentException`, `UsernameNotFoundException`을 안전하게 포착·로깅한 뒤 비인증 상태로 필터 체인을 넘겨 `JwtAuthenticationEntryPoint`가 `401`을 반환하도록 수정함.
- **검증**: `JwtRequestFilterTests` (정상 토큰, 변조 서명, 형식 오류, 삭제된 사용자 4건), `JwtUtilTests` (3건).

### 1-4. `AuthenticationController` 중복 DB 조회 제거 및 로깅 개선
- **문제**: `POST /api/v2/auth/login`에서 `AuthenticationManager.authenticate()` 성공 후 `userDetailsService.loadUserByUsername()`과 `userService.getUserByUsername()`을 추가로 호출해 로그인 1회당 DB 조회가 3회 발생함. 또한 `"Authentication faild"` 로그 오타와 포괄 `catch (Exception)` 무로깅 문제가 있었음.
- **해결**: `authenticationManager.authenticate()`가 반환한 `Authentication`의 `Principal`(`MinilogUserDetails`)에서 `id`와 `UserDetails`를 바로 꺼내 토큰을 발급하도록 단순화하고, 로그 오타 및 예외 로깅을 보강함.
- **검증**: `AuthenticationControllerTests` (성공 200, 자격 증명 오류 401).

### 1-5. `GlobalExceptionHandler`의 `AccessDeniedException` 가로채기 방지 및 500 메시지 은닉
- **문제**: `@ExceptionHandler(Exception.class)`가 `ex.getMessage()`를 그대로 500 응답 본문으로 반환하고, 메서드 보안(`@PreAuthorize`)에서 발생하는 `AccessDeniedException`까지 잡아 403 대신 500으로 변환할 위험이 있었음.
- **해결**: `AccessDeniedException`을 `NotAuthorizedException`과 함께 `403 Forbidden`으로 명시 처리하고, `Exception.class` 핸들러는 서버 로그에만 스택트레이스를 남기고 클라이언트에는 `"Internal Server Error"`만 반환하도록 수정함 (`minilog-jpa`에도 500 은닉 동일 적용).
- **검증**: `UserControllerTests`, `ArticleControllerTests`.

### 1-6. OAuth2 Principal 타입 가드 및 `.env.example` 정리
- **문제**: `OAuth2AuthenticationSuccessHandler`가 `authentication.getPrincipal()`을 무조건 `MinilogUserDetails`로 캐스팅해 Google `openid` 스코프(`OidcUser`) 등 다른 Principal 타입 유입 시 `ClassCastException`이 발생할 수 있었음. 또한 `.env.example`에 미사용 `JWT_PASSWORD`가 남아 있었음.
- **해결**: `instanceof MinilogUserDetails` 패턴 매칭 가드와 명확한 예외 메시지를 추가하고, `.env.example`에서 미사용 `JWT_PASSWORD`를 제거함.
- **검증**: `OAuth2AuthenticationSuccessHandlerTests`, `OAuth2AuthenticationFailureHandlerTests`.

### 1-7. IDOR 및 과도한 조회 권한 차단 (`FeedController`, `UserController`, `GraphQLQueryController`)
- **문제**: `GET /api/v2/feed?followerId=...`(및 GraphQL `getFeedList(followerId)`)가 클라이언트 전달 ID로 타인의 피드를 조회할 수 있었고, `GET /api/v2/user`(및 GraphQL `getUsers`)는 일반 사용자도 전체 회원 목록을 조회할 수 있었음.
- **해결**:
  - `FeedController.getFeedList()`는 `@AuthenticationPrincipal MinilogUserDetails`, `GraphQLQueryController.getFeedList()`는 `SecurityContextHolder`에서 로그인한 본인 ID만 사용하도록 변경(`schema.graphqls`의 `followerId` 인자 제거).
  - `UserController.getUsers()`와 `GraphQLQueryController.getUsers()`에 `@PreAuthorize("hasRole('ADMIN')")`을 추가해 관리자 전용으로 제한.
- **검증**: `FeedControllerTests`, `UserControllerTests.testGetUsersAsAuthorReturnsForbidden()`, `GraphQLQueryControllerTests`.

### 1-8. OAuth2 쿠키 기반 `STATELESS` 전환 (`HttpCookieOAuth2AuthorizationRequestRepository`, `SecurityConfig`)
- **문제**: OAuth2 로그인 시 `state` 검증을 위해 기본 `HttpSession` 저장소(`SessionCreationPolicy.IF_REQUIRED`)를 사용하면서 CSRF가 비활성화되어 있어, 서버 세션 생성 및 다중 인스턴스 확장 시 세션 불일치 우려가 있었음.
- **해결**:
  - `HttpCookieOAuth2AuthorizationRequestRepository`를 구현해 OAuth2 인가 요청을 서버 세션 대신 **JSON + HMAC-SHA256 서명된 HttpOnly(`SameSite=Lax`, 180초 만료) 쿠키**에 저장하고 콜백 직후 즉시 만료(`Max-Age=0`) 처리(Java 기본 직렬화 대신 JSON 사용으로 역직렬화 취약점도 차단).
  - `SecurityConfig`를 `SessionCreationPolicy.STATELESS`로 전환.
- **검증**: `HttpCookieOAuth2AuthorizationRequestRepositoryTests` (저장/복원, 변조 쿠키 거부, 삭제 만료 3건).

### 1-9. Refresh Token 회전(Rotation) 및 로그아웃(`jti` 블랙리스트) 구현
- **문제**: 기존에는 5시간짜리 Access Token만 단독 발급되어 로그아웃하거나 토큰이 탈취되어도 만료 전까지 서버에서 무효화할 수 없었음.
- **해결**:
  - `JwtUtil`: Access Token 만료를 **30분**으로 단축하고 고유 토큰 ID(`jti`) 부여.
  - `RefreshToken` / `RefreshTokenService`: `SecureRandom`으로 7일 만료 Refresh Token을 발급하고 DB에는 **SHA-256 해시만 저장**. `POST /api/v2/auth/refresh` 호출 시 기존 토큰을 폐기하고 새 Access/Refresh 쌍을 발급하는 **Refresh Token Rotation** 적용.
  - `RevokedToken` / `JwtRequestFilter`: `POST /api/v2/auth/logout` 호출 시 Refresh Token을 폐기하고 현재 Access Token의 `jti`를 `revoked_tokens` 블랙리스트에 등록해 필터에서 즉시 차단(`401`).
  - `UserService.deleteUser()`: 사용자 삭제 전 `refreshTokenRepository.deleteByUserId()` 선삭제로 FK 무결성 유지.
- **검증**: `RefreshTokenServiceTests`(4건), `AuthenticationControllerTests`(refresh/logout 3건), `JwtRequestFilterTests.testRevokedTokenLeavesUnauthenticated()`.

---

## 2. JPA 엔티티 · 데이터 무결성 보강 (`minilog-jpa`, `minilog-jpa-with-auth`, `minilog-graphql`)

### 2-1. 양방향 JPA 엔티티 Lombok `@Data` 제거
- **문제**: `User`(`@OneToMany articles`), `Article`(`@ManyToOne author`), `Follow`(`@ManyToOne follower/followee`)에 `@Data`가 적용되어 있었음.
- **위험**: `toString()`, `equals()`, `hashCode()`가 양방향 연관관계를 순환 탐색해 `StackOverflowError`를 일으키거나, 트랜잭션 외부에서 `LAZY` 프록시를 초기화해 `LazyInitializationException`을 유발할 수 있음.
- **해결**: `@Getter`, `@Setter`, `@EqualsAndHashCode(of = "id")`, `@ToString(exclude = ...)`로 교체해 연관관계와 비밀번호 필드를 `toString`/`equals`/`hashCode` 대상에서 제외함.

### 2-2. 사용자 삭제 시 `Follow` FK 제약 위반(500) 방지
- **문제**: `User`는 `Article`만 `CascadeType.ALL`로 연결되어 있어, 팔로우 관계가 존재하는 사용자를 삭제하면 `follows` 테이블의 외래 키 제약조건 위반으로 `500` 오류가 발생함.
- **해결**: `FollowRepository.deleteByFollowerIdOrFolloweeId(Long, Long)`를 추가하고 `UserService.deleteUser()`에서 사용자 삭제 전 관련 팔로우 레코드를 먼저 삭제하도록 수정함.
- **검증**: `UserServiceTests.testDeleteUserSuccess()`.

### 2-3. 중복 팔로우 · 수정 시 중복 `username` 사전 검증
- **문제**: `FollowService.follow()`와 `UserService.updateUser()`가 DB 유니크 제약조건에 의존해 중복 발생 시 `DataIntegrityViolationException` → `500`이 반환됨.
- **해결**: 저장 전 중복 여부를 조회해 `IllegalArgumentException`(`400 Bad Request`)을 명시적으로 던지도록 보강함.
- **검증**: `UserServiceTests.testUpdateUserDuplicateUsernameThrowsException()`.

---

## 3. GraphQL 보강 (`minilog-graphql`)

### 3-1. 레거시 의존성 제거 및 `deleteUser` 인가 적용
- **문제**: `build.gradle`에 Spring Boot 3와 충돌하는 `com.graphql-java-kickstart:*:11.1.0`이 혼용되어 있었고, `GraphQLMutationController.deleteUser()`에 관리자 권한 검사가 누락되어 있었음. 또한 `MinilogGraphQLExceptionResolver`의 `ErrorType` 매핑(`NOT_FOUND` ↔ `UNAUTHORIZED` / `BAD_REQUEST`)이 뒤바뀌어 있었음.
- **해결**:
  - `graphql-java-kickstart` 의존성 2줄 제거(공식 `spring-boot-starter-graphql` 기준 단일화)
  - `deleteUser`에 `@PreAuthorize("hasRole('ADMIN')")` 추가
  - `MinilogGraphQLExceptionResolver`를 `NOT_FOUND` / `FORBIDDEN`(`NotAuthorizedException`, `AccessDeniedException`) / `BAD_REQUEST`(`IllegalArgumentException`)으로 교정
  - `GraphQLQueryController.getUserById()` 반환 타입을 `UserResponse`로 통일
- **검증**: `GraphQLQueryControllerTests`(6건), `GraphQLMutationControllerTests`(8건).

---

## 4. 입력값 검증(`@Valid`) 및 `prod` 프로파일 분리 (`minilog-jpa`, `minilog-jpa-with-auth`, `minilog-graphql`)

### 4-1. Jakarta Bean Validation 도입
- **문제**: 요청 DTO(`UserRequestDto`, `ArticleRequestDto`, `FollowRequestDto`, `AuthenticationRequestDto`)가 Lombok `@NonNull`에 의존해 필수 JSON 필드 누락·공백 시 `NullPointerException` → `500 Internal Server Error`가 발생할 수 있었음.
- **해결**:
  - `spring-boot-starter-validation` 추가 및 요청 DTO에 `@NotBlank`/`@NotNull` 선언, 컨트롤러 `@RequestBody`에 `@Valid` 적용.
  - `GlobalExceptionHandler`에 `MethodArgumentNotValidException`과 `HttpMessageNotReadableException` 핸들러를 추가해 일관된 `400 Bad Request`를 반환하도록 개선.
- **검증**: `AuthenticationControllerTests.testLoginBlankInputReturnsBadRequest()`.

### 4-2. 운영(`prod`) 프로파일 분리 및 Swagger UI · GraphiQL 차단
- **문제**: `application.properties`의 `ddl-auto=update`, `show-sql=true`, Swagger UI, GraphiQL이 운영 환경에서도 그대로 노출될 위험이 있었음.
- **해결**:
  - 각 모듈에 `application-prod.properties`를 추가해 `ddl-auto=validate`, `show-sql=false`, `springdoc.api-docs.enabled=false`, `springdoc.swagger-ui.enabled=false`(및 `minilog-graphql`의 `spring.graphql.graphiql.enabled=false`) 설정.
  - `SecurityConfig`에서 `springdoc.swagger-ui.enabled` / `spring.graphql.graphiql.enabled` 값에 따라 `permitAll()`을 조건부 등록해 `prod` 프로파일에서 보안 계층에서도 접근을 차단.

---

## 5. 전체 모듈 검증 결과 (`./gradlew check --no-daemon`)

| 모듈 | 검증 항목 | 결과 |
|---|---|---|
| `minilog-jpa` | Spotless + 테스트 54건 (Testcontainers 포함) | 통과 |
| `minilog-jpa-with-auth` | Spotless + 테스트 93건 (보안·검증·IDOR·OAuth2 Stateless·Refresh/로그아웃 테스트 포함) | 통과 |
| `minilog-graphql` | Spotless + 테스트 108건 (`@GraphQlTest` 15건 + 보안·검증·IDOR·Refresh/로그아웃 테스트 포함) | 통과 |
