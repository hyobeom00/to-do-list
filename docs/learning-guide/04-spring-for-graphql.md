# 4편. Spring for GraphQL (`minilog-graphql`)

> `minilog-graphql`은 기존 REST API(`/api/v2/...`)를 그대로 유지하면서, **단일 엔드포인트(`/graphql`)로 클라이언트가 원하는 필드만 골라 요청하는 GraphQL API**를 추가한 단계입니다.

---

## 1. REST vs GraphQL 한눈에 비교

| 구분 | REST API (`/api/v2/...`) | GraphQL (`/graphql`) |
|---|---|---|
| **엔드포인트** | 리소스마다 여러 URL (`/user`, `/article`, `/follow`, `/feed`) | 보통 **단일 URL** (`POST /graphql`) |
| **HTTP 메서드** | `GET`, `POST`, `PUT`, `DELETE`로 행위 구분 | 항상 `POST` + 본문에서 `query`(조회) / `mutation`(변경) 구분 |
| **응답 데이터** | 서버가 정한 DTO 전체 필드를 무조건 받음 (Over-fetching) | 클라이언트가 **필요한 필드만 골라서** 요청 가능 |
| **테스트 도구** | Swagger UI (`/swagger-ui/index.html`) | GraphiQL (`/graphiql`) |

---

## 2. `minilog-graphql`의 핵심 파일 5가지

### ① `src/main/resources/graphql/schema.graphqls` (API 계약서)
GraphQL은 **스키마 우선(Schema-First)** 방식입니다. 서버가 어떤 조회(`Query`)와 변경(`Mutation`)을 제공하는지, 입력(`input`)과 응답(`type`)의 필드가 무엇인지 미리 정의합니다.
- `!`는 필수(Non-Null)를 뜻합니다. 예: `userId: Long!`
- 기본 타입(`String`, `Int`, `Boolean`, `ID`) 외에 `Long`과 `DateTime`을 쓰기 위해 `scalar Long`, `scalar DateTime`을 선언했습니다.

### ② `GraphQLConfig.java` (확장 스칼라 등록)
- `graphql-java-extended-scalars`의 `ExtendedScalars.DateTime`과 `ExtendedScalars.GraphQLLong`을 `RuntimeWiringConfigurer` 빈으로 등록해 스키마의 `Long`, `DateTime`을 자바의 `Long`, `OffsetDateTime`과 연결합니다.

### ③ `GraphQLQueryController.java` (`@QueryMapping`)
- REST의 `GET`에 해당합니다.
- 스키마의 `type Query`에 정의한 메서드 이름(`getArticles`, `getArticle`, `getFeedList`, `getFollowList`, `getUsers`, `getUserById`)과 자바 메서드 이름을 맞추고 `@QueryMapping`, `@Argument`를 붙입니다.
- 실제 비즈니스 로직은 새로 짜지 않고 **기존 `ArticleService`, `FollowService`, `UserService`를 그대로 재사용**합니다!

### ④ `GraphQLMutationController.java` (`@MutationMapping`)
- REST의 `POST`/`PUT`/`DELETE`에 해당합니다.
- `SecurityContextHolder`에서 현재 로그인한 `MinilogUserDetails`를 꺼내 기존 서비스에 전달합니다.
- `deleteUser`에는 `@PreAuthorize("hasRole('ADMIN')")`을 붙여 관리자만 삭제할 수 있도록 보호했습니다.

### ⑤ `MinilogGraphQLExceptionResolver.java` (GraphQL 전용 예외 처리)
- REST의 `GlobalExceptionHandler`는 HTTP 상태코드(404, 403, 400)를 돌려주지만, **GraphQL은 HTTP 상태코드가 보통 `200 OK`이고 응답 JSON의 `errors` 배열에 에러 타입을 담아 반환**합니다.
- `DataFetcherExceptionResolverAdapter`를 상속해 예외를 GraphQL `ErrorType`으로 변환합니다:
  - `ArticleNotFoundException` / `UserNotFoundException` → `ErrorType.NOT_FOUND`
  - `NotAuthorizedException` / `AccessDeniedException` → `ErrorType.FORBIDDEN`
  - `IllegalArgumentException` → `ErrorType.BAD_REQUEST`
  - 그 외 → `ErrorType.INTERNAL_ERROR`

---

## 3. GraphQL 테스트 (`@GraphQlTest` + `GraphQlTester`)

REST의 `@WebMvcTest` + `MockMvc`에 대응하는 것이 GraphQL의 **`@GraphQlTest` + `GraphQlTester`**입니다.
- `GraphQLQueryControllerTests` (6건): 쿼리 문자열을 보내 응답 경로(`.path("getArticles[0].content")`)와 `NOT_FOUND` 에러를 검증.
- `GraphQLMutationControllerTests` (8건): `SecurityContextHolder`에 가짜 `MinilogUserDetails`를 넣고 `ROLE_ADMIN`/`ROLE_AUTHOR` 권한별 `deleteUser` 성공/차단(`FORBIDDEN`)까지 검증.

---

## 4. 스스로 점검해 보기
1. GraphQL에서 기존 REST용 Service(`ArticleService` 등)를 그대로 재사용할 수 있었던 이유는 무엇인가요?
2. REST의 `GlobalExceptionHandler`와 GraphQL의 `MinilogGraphQLExceptionResolver`는 에러 응답 방식이 어떻게 다른가요?
3. `schema.graphqls`에서 `Long`과 `DateTime`을 쓰기 위해 `GraphQLConfig`가 필요했던 이유는 무엇인가요?
