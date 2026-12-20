# Spring Boot API 학습 프로젝트 (Todo · Minilog)

Spring Boot와 Java로 REST·GraphQL API를 구현하며 저장 방식의 발전 과정, 다중 엔티티 설계, 인증·인가(Spring Security · JWT · OAuth2), Docker 컨테이너화 및 AWS 클라우드 배포, 실무형 Git 운영 흐름을 함께 학습하는 프로젝트입니다. `todo-in-memory`는 메모리 기반 구현이고, `todo-mysql`은 JPA·MySQL 영속성과 보안·통합 테스트까지 확장한 단계이며, `minilog-jpa`는 다중 엔티티 기반의 Minilog API 서버, `minilog-jpa-with-auth`는 Spring Security·JWT·OAuth2 소셜 로그인(구글·카카오·네이버) 인증·인가 단계, `minilog-graphql`은 Spring for GraphQL 확장 단계, `minilog-graphql-with-docker`는 멀티 스테이지 Docker·Flyway·Actuator·AWS 배포 단계입니다.

## 구현 단계 및 현재 진행 과정

| 단계 | 모듈 | API 경로 | 저장소 / 구조 | 보안 및 테스트 | 상태 |
|---|---|---|---|---|---|
| 1단계 | `todo-in-memory` | `/api/todos/v1` | `HashMap` 인메모리 저장소, 단일 `Todo` 모델 | `@WebMvcTest` + 인메모리 단위 테스트 | 완료 |
| 2단계 | `todo-mysql` | `/api/todos/v2` | Spring Data JPA + MySQL 8, Flyway(`ddl-auto=validate`), `Entity`/`DTO`/`Mapper` 분리, `@Transactional` | Spring Security(HTTP Basic·`STATELESS`, `ROLE_USER`), `@Valid`·`ProblemDetail`, Testcontainers(`mysql:8.0.32`) 통합 테스트 (17개) | 완료 |
| 3단계 | `minilog-jpa` | `/api/v1/{user,article,follow,feed}` | Spring Data JPA + MySQL 8, 다중 엔티티(`User`/`Article`/`Follow`), JPA Auditing, JPQL 피드 조회, `GlobalExceptionHandler` | `.env` 시크릿 분리, `@WebMvcTest`·Mockito 단위 테스트, Testcontainers(`mysql:8.0.32`) 통합 테스트 (54개) | 완료 |
| 4단계 | `minilog-jpa-with-auth` | `/api/v2/{auth,user,article,follow,feed}`, `/oauth2/**` | `minilog-jpa` 기반 확장, Spring Security + JWT(`jjwt 0.12.6`, Refresh/로그아웃) + OAuth2(Google·Kakao·Naver, `STATELESS`) | `.env`(`DB_PASSWORD`, `JWT_SECRET`, OAuth2 키) 분리, 권한별 인가·JWT/Refresh/OAuth2/IDOR 테스트 + Testcontainers 통합 테스트 (93개) | 완료 |
| 5단계 | `minilog-graphql` | `/graphql`, `/graphiql`, `/api/v2/...` | `minilog-jpa-with-auth` 기반 확장, Spring for GraphQL(`schema.graphqls`, Query/Mutation, Extended Scalars) | `MinilogGraphQLExceptionResolver`, `ROLE_ADMIN` 인가·IDOR·Refresh/로그아웃·`STATELESS`, `@GraphQlTest` 15건 포함 총 108개 테스트 | 완료 |
| 6단계 | `minilog-graphql-with-docker` | `/graphql`, `/api/v2/...`, `/actuator/health` | `minilog-graphql` 기반 확장, `dev`/`prod` 프로파일 분리, Flyway(`V1__init_minilog_schema.sql`, `ddl-auto=validate`), 멀티 스테이지 + non-root `Dockerfile`, `docker-compose.yml` | `eclipse-temurin:21-jre-alpine` + `appuser` 비권한 실행, Actuator 헬스체크, `CORS_ALLOWED_ORIGINS`, 108개 테스트 + Docker 빌드 + AWS EC2(방안 A) 실전 배포 검증 | 완료 |

- `todo-in-memory`: 해시 테이블과 리스트를 사용하는 인메모리 저장소입니다. 서버를 재시작하면 데이터가 유실됩니다.
- `todo-mysql`: 인메모리 초안에서 출발해 JPA 엔티티(`Todo`), `TodoRepository`, 요청/응답 DTO(`TodoRequestDto`, `TodoResponseDto`), `EntityDtoMapper`, HTTP Basic 인증(`SecurityConfig`, `TodoAuthProperties`), Testcontainers 기반 통합 테스트로 발전시킨 단계입니다. `todo-in-memory`와 나란히 두어 저장 방식의 차이를 비교합니다.
- `minilog-jpa`: 사용자(`User`), 게시글(`Article`), 팔로우(`Follow`)와 피드(`FeedController`), 전역 예외 처리(`GlobalExceptionHandler`), JPA Auditing(`@EnableJpaAuditing`)으로 확장한 3단계 모듈입니다. `.env` 시크릿 분리, Testcontainers(`1.21.4` BOM 통일), 컨트롤러·서비스·통합 테스트 54개까지 구현 및 검증을 완료했습니다.
- `minilog-jpa-with-auth`: `minilog-jpa`를 기반으로 Spring Security, JWT(`jjwt 0.12.6`, Refresh Token 회전·로그아웃 블랙리스트), 구글·카카오·네이버 OAuth2 소셜 로그인(`STATELESS`) 및 역할(`ROLE_ADMIN`/`ROLE_AUTHOR`) 기반 인가를 구현한 4단계 모듈입니다. 총 93개 테스트 검증을 완료했습니다.
- `minilog-graphql`: `minilog-jpa-with-auth`를 기반으로 Spring for GraphQL(`schema.graphqls`, `GraphQLQueryController`, `GraphQLMutationController`, `MinilogGraphQLExceptionResolver`, `ExtendedScalars`)을 추가한 5단계 모듈입니다. 레거시 `graphql-java-kickstart` 의존성을 제거하고 `@GraphQlTest` 15건을 포함한 총 108개 테스트 검증을 완료했습니다.
- `minilog-graphql-with-docker`: `minilog-graphql`을 컨테이너·클라우드 배포용으로 완성한 6단계 모듈입니다. `eclipse-temurin:21-jdk-alpine` → `eclipse-temurin:21-jre-alpine` 멀티 스테이지 빌드, non-root(`appuser`) 실행, `dev`/`prod` 프로파일 분리, Flyway(`V1__init_minilog_schema.sql`, `ddl-auto=validate`), Spring Boot Actuator(`/actuator/health`), `CORS_ALLOWED_ORIGINS`, `docker-compose.yml`(MySQL 8.0.32 헬스체크 연동) 구현 및 AWS EC2 실전 배포 검증까지 완료했습니다.

## 기술 스택

- Java 21
- Spring Boot 3.5.16
- Spring Data JPA / MySQL 8 (`mysql-connector-j`) / Flyway (`todo-mysql`, `minilog-graphql-with-docker`)
- Spring Boot Actuator (`/actuator/health` 헬스체크 — `minilog-graphql-with-docker`)
- Spring Security (HTTP Basic, BCrypt — `todo-mysql` / JWT `jjwt 0.12.6` + OAuth2 Client — `minilog-jpa-with-auth`, `minilog-graphql`)
- Spring for GraphQL / GraphQL Java Extended Scalars 24.0 (`minilog-graphql`)
- Gradle Wrapper 8.8 / Spotless (Google Java Format AOSP)
- Springdoc OpenAPI 2.10.2 (Swagger UI)
- JUnit 5 / Testcontainers (`mysql:8.0.32`)
- Docker (Multi-stage Alpine JRE + non-root) / Docker Compose (`minilog-graphql-with-docker`)

## 시작하기

Java 21이 설치되어 있는지 확인한 뒤 실행할 모듈 디렉터리에서 애플리케이션을 기동합니다.

### 1) `todo-in-memory` (v1)

```bash
cd todo-in-memory
./gradlew bootRun
```

애플리케이션은 기본적으로 `http://localhost:8080`에서 실행됩니다. API 문서 UI는 `http://localhost:8080/swagger-ui/index.html`에서 확인할 수 있습니다. Todo API 기본 경로는 `/api/todos/v1`이며, 전체·단건 조회(`GET`), 생성(`POST`), 수정(`PUT`), 삭제(`DELETE`)를 지원합니다.

### 2) `todo-mysql` (v2)

MySQL 서버(`localhost:3306`)와 `todo_db` 데이터베이스가 준비되어 있어야 합니다. `todo-mysql` 디렉터리에서 예시 환경 파일을 복사하고 DB 및 API Basic 인증 값을 로컬 값으로 수정한 뒤 실행합니다.

```bash
cd todo-mysql
cp .env.example .env
# .env의 DB_PASSWORD와 TODO_AUTH_PASSWORD를 로컬 비밀번호로 설정
./gradlew bootRun
```

- API 기본 경로는 `/api/todos/v2`이며, 모든 요청은 `.env`에 설정한 계정으로 HTTP Basic 인증(`ROLE_USER`)이 필요합니다.
- `.env`는 Git에서 제외됩니다. `application.properties`는 환경 변수 또는 로컬 `.env` 파일에서 DB와 인증 설정을 읽습니다. `.env.example`에는 실제 비밀번호를 넣지 마세요.

### 3) `minilog-jpa`

MySQL 서버(`localhost:3307`)와 `minilog_db` 데이터베이스가 준비되어 있어야 합니다. `minilog-jpa` 디렉터리에서 예시 환경 파일을 복사하고 DB 비밀번호를 로컬 값으로 수정한 뒤 실행합니다.

```bash
cd minilog-jpa
cp .env.example .env
# .env의 DB_PASSWORD를 로컬 비밀번호로 설정
./gradlew bootRun
```

- API 문서는 `http://localhost:8080/swagger-ui/index.html`에서 확인할 수 있으며, `/api/v1/user`, `/api/v1/article`, `/api/v1/follow`, `/api/v1/feed` 엔드포인트를 제공합니다.
- `.env`는 Git에서 제외되며, `application.properties`는 환경 변수 또는 로컬 `.env` 파일에서 DB 설정을 읽습니다.
- `minilog-jpa`의 초기 빌드·의존성 호환성 및 보안 설정 내역은 [docs/minilog-jpa-setup.md](docs/minilog-jpa-setup.md)를 참고하세요.

### 4) `minilog-jpa-with-auth`

`minilog-jpa`와 동일한 MySQL 서버(`localhost:3307`, `minilog_db`)를 사용하며, JWT 서명용 비밀키(`JWT_SECRET`)와 OAuth2 클라이언트 키(선택) 설정이 필요합니다.

```bash
cd minilog-jpa-with-auth
cp .env.example .env
# .env의 DB_PASSWORD, JWT_SECRET 및 사용할 OAuth2 키를 로컬 값으로 설정
./gradlew bootRun
```

- `/api/v2/auth/login`으로 JWT를 발급받거나 `/oauth2/authorization/{google|kakao|naver}` 소셜 로그인으로 JWT를 발급받을 수 있습니다.
- 로컬 개발에서는 `.env` 파일을 사용하고, 운영·배포 환경에서는 코드 수정 없이 OS 환경 변수(GitHub Actions Secrets, AWS SSM Parameter Store 등) 또는 시크릿 매니저로 주입하는 구조를 따릅니다.

### 5) `minilog-graphql`

`minilog-jpa-with-auth`와 동일한 MySQL 서버 및 `.env` 구성을 사용하며, GraphQL 엔드포인트(`/graphql`)와 GraphiQL 콘솔(`/graphiql`)을 제공합니다.

```bash
cd minilog-graphql
cp .env.example .env
# .env의 DB_PASSWORD, JWT_SECRET 등을 로컬 값으로 설정
./gradlew bootRun
```

- 상세한 보안·리팩터링 백로그는 [docs/REFACTORING_ROADMAP.md](docs/REFACTORING_ROADMAP.md)를 참고하세요.

### 6) `minilog-graphql-with-docker`

Docker Compose로 MySQL 8.0.32와 애플리케이션을 한 번에 기동할 수 있습니다.

```bash
cd minilog-graphql-with-docker
cp .env.example .env
# .env의 DB_PASSWORD, MYSQL_ROOT_PASSWORD, JWT_SECRET 등을 로컬 값으로 설정
docker compose up --build
```

- 기본 `SPRING_PROFILES_ACTIVE=dev`로 기동되며, 운영 모드 검증 시 `.env`에서 `SPRING_PROFILES_ACTIVE=prod`로 전환하면 Flyway(`ddl-auto=validate`)가 스키마를 검증하고 Swagger UI, GraphiQL, `show-sql`, `/actuator/health` 외 액추에이터가 모두 차단됩니다.
- AWS 배포 절차와 EC2 실전 트러블슈팅 기록은 [docs/learning-guide/07-aws-deployment-guide.md](docs/learning-guide/07-aws-deployment-guide.md)와 [docs/learning-guide/08-ec2-deployment-troubleshooting.md](docs/learning-guide/08-ec2-deployment-troubleshooting.md)를 참고하세요.

## 테스트 및 검증

```bash
# 1단계: todo-in-memory 검증
cd todo-in-memory
./gradlew check

# 2단계: todo-mysql 검증 (Docker 실행 필요 — Testcontainers MySQL 8.0.32 자동 기동)
cd ../todo-mysql
./gradlew check

# 3단계: minilog-jpa 검증 (Docker 실행 필요 — 54개 테스트)
cd ../minilog-jpa
./gradlew check

# 4단계: minilog-jpa-with-auth 검증 (Docker 실행 필요 — 93개 테스트)
cd ../minilog-jpa-with-auth
./gradlew check

# 5단계: minilog-graphql 검증 (Docker 실행 필요 — 108개 테스트)
cd ../minilog-graphql
./gradlew check

# 6단계: minilog-graphql-with-docker 검증 (Docker 실행 필요 — 108개 테스트 + Docker 이미지 빌드)
cd ../minilog-graphql-with-docker
./gradlew check
docker build -t minilog-graphql-with-docker:local .
```

- `todo-mysql`, `minilog-jpa`, `minilog-jpa-with-auth`, `minilog-graphql`, `minilog-graphql-with-docker`의 통합 테스트는 Testcontainers를 사용하므로 로컬 MySQL이나 `.env` 파일 없이도 Docker 환경에서 독립적으로 검증할 수 있습니다.
- GitHub Actions는 Java 21 환경에서 전체 6개 모듈의 `./gradlew check --no-daemon`을 병렬로 실행합니다.

## 프로젝트 구조

```text
.
├── .agents/
│   └── skills/
│       └── module-verify-and-pr/
│           └── SKILL.md
├── .github/
│   ├── PULL_REQUEST_TEMPLATE.md
│   └── workflows/ci.yml
├── docs/
│   ├── REFACTORING_ROADMAP.md
│   ├── git-workflow.md
│   ├── learning-guide/
│   │   ├── 01-spring-boot-basics-and-jpa.md
│   │   ├── 02-minilog-jpa-entities.md
│   │   ├── 03-security-jwt-and-oauth2.md
│   │   ├── 04-spring-for-graphql.md
│   │   ├── 05-refactoring-deep-dive.md
│   │   ├── 06-docker-and-profiles.md
│   │   ├── 07-aws-deployment-guide.md
│   │   └── 08-ec2-deployment-troubleshooting.md
│   ├── minilog-jpa-setup.md
│   └── minilog-security-and-integrity.md
├── todo-in-memory/
│   ├── build.gradle
│   ├── gradle/wrapper/
│   └── src/
│       ├── main/java/com/asdf/todo/
│       │   ├── config/
│       │   ├── controller/
│       │   ├── model/
│       │   ├── repository/
│       │   └── service/
│       └── test/java/com/asdf/todo/
├── todo-mysql/
│   ├── .env.example
│   ├── build.gradle
│   ├── gradle/wrapper/
│   └── src/
│       ├── main/java/com/asdf/todo/
│       │   ├── config/
│       │   ├── controller/
│       │   ├── dto/
│       │   ├── entity/
│       │   ├── repository/
│       │   ├── service/
│       │   └── util/
│       └── test/java/com/asdf/todo/
├── minilog-jpa/
│   ├── .env.example
│   ├── build.gradle
│   ├── gradle/wrapper/
│   └── src/
│       ├── main/java/com/asdf/minilog/
│       │   ├── config/
│       │   ├── controller/
│       │   ├── dto/
│       │   ├── entity/
│       │   ├── exception/
│       │   ├── repository/
│       │   ├── service/
│       │   └── util/
│       └── test/java/com/asdf/minilog/
│           ├── controller/
│           └── service/
├── minilog-jpa-with-auth/
│   ├── .env.example
│   ├── build.gradle
│   ├── gradle/wrapper/
│   └── src/
│       ├── main/java/com/asdf/minilog/
│       │   ├── config/
│       │   ├── controller/
│       │   ├── dto/
│       │   ├── entity/
│       │   ├── exception/
│       │   ├── repository/
│       │   ├── security/
│       │   │   └── oauth2/
│       │   ├── service/
│       │   └── util/
│       └── test/java/com/asdf/minilog/
│           ├── controller/
│           ├── security/oauth2/
│           └── service/
├── minilog-graphql/
│   ├── .env.example
│   ├── build.gradle
│   ├── gradle/wrapper/
│   └── src/
│       ├── main/
│       │   ├── java/com/asdf/minilog/
│       │   │   ├── config/
│       │   │   ├── controller/
│       │   │   ├── dto/
│       │   │   ├── entity/
│       │   │   ├── exception/
│       │   │   ├── graphql/
│       │   │   │   ├── input/
│       │   │   │   └── response/
│       │   │   ├── repository/
│       │   │   ├── security/
│       │   │   │   └── oauth2/
│       │   │   ├── service/
│       │   │   └── util/
│       │   └── resources/graphql/schema.graphqls
│       └── test/java/com/asdf/minilog/
│           ├── controller/
│           ├── graphql/
│           ├── security/oauth2/
│           └── service/
├── minilog-graphql-with-docker/
│   ├── .dockerignore
│   ├── .env.example
│   ├── Dockerfile
│   ├── docker-compose.yml
│   ├── build.gradle
│   └── src/
├── CONTRIBUTING.md
└── README.md
```

## Git 구조 및 운영 과정

`main`은 안정 및 배포 브랜치로 GitHub Ruleset으로 보호하고, `dev`는 일상적인 개발 브랜치로 사용합니다. 1인 학습 프로젝트에서는 브랜치가 불필요하게 복잡해지지 않도록 `dev`에서 개발·검증·푸시하고, 단계 완료 시 `dev → main` PR로 병합하는 흐름을 따릅니다.

```text
[개발] dev 브랜치에서 커밋 & ./gradlew check 검증 ──▶ git push origin dev
                                                           │
                                              GitHub에서 dev → main PR 생성
                                                           │
                                               CI 통과 및 검토 후 Merge
                                                           ▼
[배포] main 브랜치(Ruleset 보호: 직접 푸시·강제 푸시 금지) 반영
                                                           │
[동기화] 로컬에서 git fetch --prune && git fetch origin main:main
```

### 일상 작업 루틴

```bash
# 1. dev 브랜치에서 작업 후 검증·커밋·푸시
git switch dev
cd minilog-jpa
./gradlew check
cd ..
git add <changed-files>
git commit -m "feat(minilog-jpa): 변경 내용 요약"
git push origin dev

# 2. GitHub에서 dev → main PR 생성 및 병합 후 로컬 main 동기화
git fetch --prune
git fetch origin main:main

# 3. 필요 시 별도 기능 브랜치를 썼다면 병합 직후 삭제
git branch -d feat/<branch-name>
```

`dev`를 처음 원격에 푸시할 때는 `git push -u origin dev`로 upstream을 설정하고, 이후에는 `git push`를 사용합니다. 상세한 커밋 메시지 규칙, PR 체크리스트, `main` Ruleset 설정은 [CONTRIBUTING.md](CONTRIBUTING.md)를, 실무 Git 명령어 및 충돌 대응 가이드는 [docs/git-workflow.md](docs/git-workflow.md)를, 교재 대비 후속 리팩터링 및 보안 학습 백로그는 [docs/REFACTORING_ROADMAP.md](docs/REFACTORING_ROADMAP.md)를, 3단계 초기 설정 기록은 [docs/minilog-jpa-setup.md](docs/minilog-jpa-setup.md)를, `minilog-*` 보안·JPA·데이터 무결성 보강 기록은 [docs/minilog-security-and-integrity.md](docs/minilog-security-and-integrity.md)를, 입문자용 단계별 학습 가이드는 [docs/learning-guide/](docs/learning-guide/01-spring-boot-basics-and-jpa.md)를 참고하세요. 프로젝트 전용 커스텀 AI 스킬은 [.agents/skills/](.agents/skills/module-verify-and-pr/SKILL.md)에서 팀 공유용으로 관리합니다.

## 출처 및 참고 자료

- **도서**: 『스프링 부트 개발자 온보딩 가이드』 (박상현 저)
- **공식 예제 저장소**: [sean-lab/eog-springboot3-public](https://github.com/sean-lab/eog-springboot3-public)

이 저장소는 위 도서의 예제 구조를 참고하여 개인 학습 목적으로 구현한 프로젝트입니다. 기본 예제 코드의 저작권은 원저자 및 출판사에 있으며, 시크릿 분리(`.env`), Spring Security(HTTP Basic · JWT · OAuth2), Bean Validation(`@Valid`), `prod` 프로파일 분리, Testcontainers 독립 테스트, Git 협업 규칙(Ruleset/PR/CI) 등은 학습 과정에서 직접 보완·확장했습니다.
