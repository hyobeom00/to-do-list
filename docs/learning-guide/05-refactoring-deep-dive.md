# 5편. 우리가 진행한 리팩터링 전/후 비교 총정리 (왜 고쳤을까?)

> 교재 코드는 학습을 단순화하기 위해 실무에서 위험한 패턴이나 버그가 섞여 있는 경우가 많습니다. 이 문서는 **우리가 직접 수정한 10가지 핵심 리팩터링**을 "전(교재 원형) vs 후(개선 코드)"로 비교해 복습하기 쉽게 정리한 노트입니다.

---

## 1. `username == "admin"` 하드코딩 권한 상승 제거 (`UserService`)
- **전(문제)**: `if (userRequestDto.getUsername().equals("admin")) roles.add(Role.ROLE_ADMIN);`
- **왜 위험한가?**: 회원가입(`POST /api/v2/user`)은 로그인 없이 누구나 호출할 수 있습니다. 해커가 `username: "admin"`으로 가입하는 순간 관리자 권한을 얻어 모든 사용자를 삭제할 수 있습니다.
- **후(해결)**: 일반 회원가입에서는 무조건 `ROLE_AUTHOR`만 부여. 관리자 계정은 DB 초기 시드나 별도 내부 승인 절차로만 부여해야 합니다.

---

## 2. `User` 엔티티의 `static BCryptPasswordEncoder` 제거 (`User`, `UserService`)
- **전(문제)**: `User` 엔티티 안에 `private static PasswordEncoder passwordEncoder = new BCryptPasswordEncoder();`를 두고 `setPassword()` 안에서 직접 암호화.
- **왜 문제인가?**:
  1. 엔티티는 순수한 데이터/도메인 객체여야 하는데 암호화 기술에 강하게 결합됨.
  2. 이미 암호화된 비밀번호를 `User.builder().password(encoded)`로 넘기면 **두 번 암호화(이중 해싱)**되어 로그인이 영원히 실패함.
  3. `SecurityConfig`의 `PasswordEncoder` 빈 설정을 바꿔도 `User` 엔티티에는 반영되지 않음.
- **후(해결)**: `User`에서 인코더를 완전히 제거하고, 스프링 빈 `PasswordEncoder`를 `UserService`와 `CustomOAuth2UserService`에 주입받아 서비스 계층에서만 암호화.

---

## 3. `JwtRequestFilter` 위변조·삭제 사용자 예외 처리
- **전(문제)**: `IllegalArgumentException`과 `ExpiredJwtException`만 `catch`.
- **왜 문제인가?**: 서명이 변조된 토큰(`SignatureException`), 깨진 문자열(`MalformedJwtException`), 이미 탈퇴한 유저의 토큰(`UsernameNotFoundException`)이 들어오면 필터에서 예외가 터져 **401이 아니라 500 서버 장애**로 응답됨.
- **후(해결)**: 상위 예외인 `JwtException`과 `UsernameNotFoundException`을 잡아 경고 로그만 남기고 비인증 상태로 넘김 → `JwtAuthenticationEntryPoint`가 깔끔하게 `401 Unauthorized` 반환.

---

## 4. `AuthenticationController` 로그인 시 DB 3회 조회 → 1회로 최적화
- **전(문제)**:
  1. `authenticationManager.authenticate(...)` → 내부에서 DB 1회 조회
  2. `userDetailsService.loadUserByUsername(...)` → DB 2회 조회
  3. `userService.getUserByUsername(...)` → DB 3회 조회
- **후(해결)**: 1번이 반환하는 `Authentication.getPrincipal()` 안에 이미 `MinilogUserDetails`(`id`, `username`, `authorities`)가 들어 있으므로 그대로 꺼내서 JWT 발급! DB 조회가 3회 → 1회로 줄어듦.

---

## 5. `GlobalExceptionHandler`의 `@PreAuthorize` 충돌 방지 & 500 메시지 은닉
- **전(문제)**:
  1. `@ExceptionHandler(Exception.class)`가 `@PreAuthorize`에서 던진 `AccessDeniedException`까지 가로채서 **403 대신 500**으로 바꿀 위험.
  2. `return new ResponseEntity<>(ex.getMessage(), 500)`으로 내부 DB 에러·클래스명 등이 클라이언트에 그대로 노출됨.
- **후(해결)**:
  1. `@ExceptionHandler({NotAuthorizedException.class, AccessDeniedException.class})` → `403 Forbidden` 명시.
  2. `Exception.class`는 서버 로그(`logger.error`)에만 상세 기록하고, 클라이언트에는 `"Internal Server Error"`만 반환.

---

## 6. 양방향 JPA 엔티티(`User`, `Article`, `Follow`)에서 `@Data` 제거
- **전(문제)**: `User`와 `Article` 양쪽에 Lombok `@Data` 적용.
- **왜 위험한가?**: `@Data`가 자동으로 만드는 `toString()`이 `User.articles` → `Article.author` → `User.articles` → ... 무한 루프를 돌아 **`StackOverflowError`**를 일으킬 수 있음. 또한 `LAZY` 필드를 건드려 불필요한 SQL이나 `LazyInitializationException` 유발.
- **후(해결)**: `@Getter`, `@Setter`, `@EqualsAndHashCode(of = "id")`, `@ToString(exclude = {"articles", "password"})`로 필요한 것만 명시.

---

## 7. 데이터 무결성 3종 보강 (`Follow` 선삭제 · 중복 팔로우 · 중복 `username`)
- **전(문제)**:
  - 팔로우 관계가 있는 유저를 삭제하면 DB 외래 키 제약조건 때문에 `500` 에러 발생.
  - 이미 팔로우한 사람을 또 팔로우하거나, 회원 수정 시 남의 `username`으로 바꾸면 DB 유니크 제약조건 때문에 `500` 에러 발생.
- **후(해결)**:
  - `UserService.deleteUser()`에서 `followRepository.deleteByFollowerIdOrFolloweeId(id, id)`로 관련 팔로우를 먼저 정리.
  - `FollowService.follow()`와 `UserService.updateUser()`에서 저장 전 중복을 검사해 `IllegalArgumentException` → `400 Bad Request` 반환.

---

## 8. Lombok `@NonNull` → Jakarta Bean Validation (`@Valid`) 전환
- **전(문제)**: 클라이언트가 `{"username": ""}`이나 필수 필드를 빼고 보내면 Lombok `@NonNull`이 `NullPointerException`을 던져 `400` 대신 `500`이 발생함.
- **후(해결)**: `spring-boot-starter-validation`을 추가하고 DTO에 `@NotBlank`/`@NotNull`, 컨트롤러에 `@Valid` 적용 + `GlobalExceptionHandler`에서 `MethodArgumentNotValidException`을 `400 Bad Request`로 처리.

---

## 9. `prod` 프로파일 분리 (`application-prod.properties` + `SecurityConfig`)
- **전(문제)**: 개발 편의를 위해 켜둔 `ddl-auto=update`(운영 DB 스키마 임의 변경 위험), `show-sql=true`(로그 폭증), Swagger UI, GraphiQL이 운영 환경에서도 그대로 노출됨.
- **후(해결)**:
  - `application-prod.properties`에 `ddl-auto=validate`, `show-sql=false`, `springdoc.*=false`, `graphiql.enabled=false` 설정.
  - `SecurityConfig`에서도 해당 플래그가 `true`일 때만 `permitAll()`을 허용해 이중으로 차단.

---

## 10. GraphQL 레거시 의존성 제거 및 `deleteUser` 인가 보강
- **전(문제)**: `minilog-graphql/build.gradle`에 Spring Boot 3와 충돌하는 구버전 `graphql-java-kickstart:11.1.0`이 섞여 있었고, GraphQL `deleteUser`에는 관리자 체크가 없었으며, 예외 리졸버의 `ErrorType` 매핑이 뒤바뀌어 있었음.
- **후(해결)**: 공식 `spring-boot-starter-graphql`만 남기고, `deleteUser`에 `@PreAuthorize("hasRole('ADMIN')")` 추가, `NOT_FOUND`/`FORBIDDEN`/`BAD_REQUEST` 매핑 교정 후 `@GraphQlTest` 14건으로 검증 완료.

---

## 11. `ddl-auto=update` → Flyway + `ddl-auto=validate` 전환 (`todo-mysql`)
- **전(문제)**: `spring.jpa.hibernate.ddl-auto=update`는 Hibernate가 엔티티 변경에 맞춰 운영 DB 테이블을 임의로 수정하므로, 컬럼 이름 변경·데이터 유실·예상치 못한 테이블 락(Lock) 위험이 있음.
- **후(해결)**:
  1. `flyway-core` + `flyway-mysql`(Flyway 10.x MySQL 8 지원 모듈) 의존성 추가.
  2. `src/main/resources/db/migration/V1__create_todo_table.sql`에 버전 관리용 테이블 생성 SQL 작성(`boolean` ↔ MySQL `BIT(1)` 일치).
  3. `spring.flyway.enabled=true`, `spring.flyway.baseline-on-migrate=true`, `spring.jpa.hibernate.ddl-auto=validate` 설정으로 Flyway가 스키마를 적용하고 Hibernate는 일치 여부만 검증하도록 역할 분리.
  4. Testcontainers MySQL 8.0.32 통합 테스트 17건으로 실제 마이그레이션 및 `validate` 통과 확인.

---

## 12. IDOR(부적절한 객체 직접 참조) 및 과도한 조회 권한 차단
- **IDOR란?**: 클라이언트가 보낸 숫자 ID(`?followerId=2` 등)를 서버가 "본인이 맞는지" 확인하지 않고 그대로 DB 조회에 써서 **남의 데이터를 훔쳐볼 수 있는 취약점**(OWASP Top 10 1위).
- **전(문제)**:
  - `GET /api/v2/feed?followerId=2`로 로그인한 `alice(id=1)`가 `bob(id=2)`의 개인 피드를 조회할 수 있었음.
  - `GET /api/v2/user` 및 GraphQL `getUsers`로 일반 사용자가 전체 회원 목록을 조회할 수 있었음.
- **후(해결)**:
  - 피드 조회에서 `followerId` 파라미터를 없애고, 서버가 JWT에서 검증한 `@AuthenticationPrincipal MinilogUserDetails`(GraphQL은 `SecurityContextHolder`)의 `id`로 **항상 본인 피드만 조회**하도록 변경.
  - 전체 회원 목록 조회(`getUsers`)에는 `@PreAuthorize("hasRole('ADMIN')")`을 붙여 일반 사용자 접근 시 `403 Forbidden`(GraphQL은 `ErrorType.FORBIDDEN`)을 반환하도록 차단.

---

## 13. OAuth2 쿠키 기반 `STATELESS` 전환 (`HttpCookieOAuth2AuthorizationRequestRepository`)
- **전(문제)**: JWT API는 서버 세션을 쓰지 않으려고 도입했는데, OAuth2 로그인 시 `state`(CSRF 방지용 난수)를 잠깐 보관하려고 Spring Security 기본 `HttpSession`을 쓰면서 `SessionCreationPolicy.IF_REQUIRED`가 남아 있었음.
- **왜 JSON + HMAC-SHA256 서명 쿠키를 썼을까?**:
  - 흔한 예제처럼 Java `SerializationUtils`로 객체를 직렬화해 쿠키에 넣으면, 변조된 쿠키를 역직렬화할 때 **원격 코드 실행(역직렬화 취약점)** 위험이 생김.
  - 대신 필요한 필드만 JSON으로 직렬화하고 서버 비밀키(`jwt.secret`)로 **HMAC-SHA256 서명**을 붙여 `HttpOnly`, `SameSite=Lax`, `Max-Age=180` 쿠키로 저장하면 변조 즉시 거부되고 콜백 직후 쿠키가 삭제됨.
- **후(해결)**: `SecurityConfig`를 `SessionCreationPolicy.STATELESS`로 전환해 서버 메모리에 세션을 전혀 만들지 않는 완전한 Stateless 구조 완성.

---

## 14. Refresh Token 회전(Rotation) 및 로그아웃(`jti` 블랙리스트)
- **전(문제)**: 5시간 유효 Access Token만 발급하면, 사용자가 로그아웃을 눌러도 토큰이 5시간 동안 계속 살아 있어 탈취 시 막을 방법이 없음.
- **핵심 원리**:
  1. **짧은 Access Token (30분) + `jti`(토큰 고유 번호)**: 평소 API 호출에 쓰되 수명을 짧게 유지.
  2. **긴 Refresh Token (7일) + SHA-256 해시 저장**: 만료된 Access Token을 새로 발급받는 용도. 비밀번호처럼 DB에는 원문이 아니라 **SHA-256 해시만 저장**해 DB 유출 시에도 안전.
  3. **Rotation(회전)**: `/api/v2/auth/refresh`로 재발급할 때마다 기존 Refresh Token은 즉시 폐기(`revoked=true`)하고 새 쌍을 발급해 재사용 공격 차단.
  4. **즉시 로그아웃 (`/api/v2/auth/logout`)**: Refresh Token을 폐기하고, 현재 Access Token의 `jti`를 `revoked_tokens` 블랙리스트에 등록해 `JwtRequestFilter`가 즉시 거부(`401`)하도록 처리.

---

## 15. Spring Boot `3.3.1` → `3.5.16` 버전 업그레이드 (CVE 대응 및 BOM 호환성)
- **왜 업그레이드할까?**: 구 패치 버전(`3.3.1`)의 Spring Framework·Tomcat·Jackson 등에 보고된 보안 취약점(CVE)을 패치하기 위해 3.5.x 최종 OSS 버전(`3.5.16`)으로 올림.
- **업그레이드 중 실제로 마주친 3가지 호환성 포인트**:
  1. **Springdoc OpenAPI 호환성**: `2.6.0`은 Spring Boot 3.4+와 내부 API 충돌 위험이 있어 **`2.10.2`**로 함께 업그레이드.
  2. **BOM 버전 충돌 해결 (`minilog-graphql`)**: `build.gradle`에 하드코딩해 둔 `graphql-java:22.0`이 Spring Boot 3.5 BOM의 Spring for GraphQL 1.4(`graphql-java 24.x`)와 충돌해 `NoClassDefFoundError` 발생 → 하드코딩을 제거해 BOM에 맡기고 `graphql-java-extended-scalars:24.0`으로 정렬해 해결.
  3. **테스트 애노테이션 변경**: Spring Boot 3.4부터 `@MockBean`이 deprecated되고 **`@MockitoBean`**(`org.springframework.test.context.bean.override.mockito.MockitoBean`)이 표준으로 대체됨(`todo-mysql` 우선 적용).
