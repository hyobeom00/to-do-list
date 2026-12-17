# 3편. Spring Security · JWT · OAuth2 소셜 로그인 (`minilog-jpa-with-auth`)

> `minilog-jpa`에서는 누구나 아무 사람의 `authorId`를 넣어서 글을 쓰거나 타인의 계정을 삭제할 수 있었습니다. `minilog-jpa-with-auth`는 **"당신이 누구인지 확인(인증, Authentication)"**하고 **"이 작업을 할 권한이 있는지 확인(인가, Authorization)"**하는 단계입니다.

---

## 1. Spring Security 요청 흐름 한눈에 보기

클라이언트가 API를 호출하면 Controller에 도착하기 전에 **보안 필터 체인(`SecurityFilterChain`)**을 통과합니다.

```text
[클라이언트 요청]
  Header: Authorization: Bearer eyJhbGciOiJIUzI1NiJ9...
        │
        ▼
┌─────────────────────────────────────────┐
│ JwtRequestFilter (우리가 만든 커스텀 필터) │
│  1. "Bearer " 뒤의 JWT 문자열 추출        │
│  2. JwtUtil로 서명·만료 검증 & username 추출│
│  3. DB에서 UserDetails 조회              │
│  4. SecurityContextHolder에 인증 정보 저장 │
└─────────────────────────────────────────┘
        │
        ▼
┌─────────────────────────────────────────┐
│ SecurityConfig 인가 규칙 검사             │
│  - /api/v2/auth/login → 누구나 허용      │
│  - POST /api/v2/user  → 누구나 허용(가입) │
│  - DELETE /api/v2/user/{id} → ADMIN만    │
│  - 나머지 모든 요청 → 인증된 사용자만     │
└─────────────────────────────────────────┘
        │ (미인증이면 JwtAuthenticationEntryPoint → 401 JSON 반환)
        ▼
[Controller]
  @AuthenticationPrincipal MinilogUserDetails userDetails
  → "지금 로그인한 사람이 누구인지" 바로 꺼내서 사용!
```

---

## 2. JWT(JSON Web Token)는 무엇이고 왜 쓸까?

- **세션 방식**: 서버 메모리에 "세션ID = alice"를 저장해 두고 쿠키로 확인. 서버가 여러 대(스케일 아웃)면 세션을 공유해야 하는 부담이 생김.
- **JWT 방식**: 로그인 성공 시 서버가 **비밀키(`jwt.secret`)로 서명한 출입증(문자열)**을 발급해 줍니다.
  - 구조: `Header.Payload.Signature` (점으로 구분된 3부분)
  - Payload 안에 `sub`(username), `userId`, `iat`(발급 시각), `exp`(만료 시각, 현재 5시간)가 들어 있습니다.
  - **중요**: Payload는 암호화가 아니라 Base64 인코딩일 뿐이라 누구나 열어볼 수 있으므로 **비밀번호 같은 민감 정보는 절대 넣지 않습니다**. 대신 누군가 내용을 1글자라도 고치면 **Signature(서명) 검증이 실패**합니다.

### 우리 코드의 JWT 관련 클래스 역할
- `JwtUtil`: JWT 생성(`generateToken`), 서명/만료 검증(`validateToken`), `username`/`userId` 추출 (`jjwt 0.12.6` 최신 API 사용).
- `JwtRequestFilter`: 매 HTTP 요청마다 `Authorization: Bearer ...` 헤더를 검사해 `SecurityContextHolder`에 로그인 사용자를 등록.
- `JwtAuthenticationEntryPoint`: 인증 없이 보호된 API에 접근했을 때 `401 Unauthorized` JSON(`{"message":"Unauthorized"}`) 반환.
- `MinilogUserDetails`: 스프링 시큐리티가 이해하는 사용자 객체(`UserDetails`)이면서 동시에 OAuth2 사용자(`OAuth2User`)를 구현해 두 인증 방식을 하나로 통일.

---

## 3. 일반 로그인과 권한 확인 흐름

1. **회원가입 (`POST /api/v2/user`)**: `UserService.createUser()`가 비밀번호를 `BCryptPasswordEncoder`로 해싱해 저장하고 `ROLE_AUTHOR` 권한 부여.
2. **로그인 (`POST /api/v2/auth/login`)**:
   - `AuthenticationController`가 `AuthenticationManager.authenticate(...)` 호출
   - 내부적으로 `MinilogUserDetailService.loadUserByUsername()`이 DB에서 유저를 찾고, `BCryptPasswordEncoder`로 비밀번호 일치 여부 검증
   - 성공하면 `JwtUtil.generateToken(...)`으로 JWT 발급 후 반환
3. **권한 확인 (본인 확인 & 관리자 확인)**:
   - 게시글 작성/수정/삭제, 팔로우/언팔로우 시 클라이언트가 보낸 `authorId`/`followerId`를 믿지 않고, **JWT에서 꺼낸 `@AuthenticationPrincipal MinilogUserDetails`**의 `id`를 사용합니다.
   - `ArticleService.updateArticle/deleteArticle`: 작성자 ID != 로그인 유저 ID → `NotAuthorizedException` → `403 Forbidden`.
   - `UserController.deleteUser`: `@PreAuthorize("hasRole('ADMIN')")` + `SecurityConfig` URL 규칙으로 관리자만 삭제 가능.

---

## 4. OAuth2 소셜 로그인 (Google · Kakao · Naver) 흐름

구글·카카오·네이버는 각자 사용자 정보 JSON 모양이 다릅니다.
- **Google**: `{ "sub": "...", "email": "...", "name": "..." }`
- **Kakao**: `{ "id": 12345, "kakao_account": { "email": "...", "profile": { "nickname": "..." } } }`
- **Naver**: `{ "response": { "id": "...", "email": "...", "name": "..." } }`

그래서 **어댑터/팩토리 패턴**으로 통일했습니다.
1. `OAuth2UserInfo` 인터페이스 (`getProvider()`, `getProviderId()`, `getEmail()`, `getName()`)
2. `GoogleOAuth2UserInfo`, `KakaoOAuth2UserInfo`, `NaverOAuth2UserInfo`가 각자 JSON 파싱 담당
3. `OAuth2UserInfoFactory.of(registrationId, attributes)`가 제공자에 맞는 구현체 반환
4. `CustomOAuth2UserService`가 `(provider, providerId)`로 기존 회원을 찾고, 없으면 `ROLE_AUTHOR`로 자동 회원가입
5. `OAuth2AuthenticationSuccessHandler`가 로그인 성공 시 Minilog 자체 JWT를 발급해 JSON으로 반환

---

## 5. 스스로 점검해 보기
1. 인증(Authentication, 401)과 인가(Authorization, 403)의 차이는 무엇인가요?
2. `ArticleController`에서 요청 본문의 `authorId` 대신 `@AuthenticationPrincipal`을 쓰는 이유는 무엇인가요?
3. JWT의 Payload에 비밀번호를 넣으면 안 되는 이유는 무엇인가요?
