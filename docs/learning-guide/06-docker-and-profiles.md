# 6편. Docker 컨테이너화와 `dev`/`prod` 프로파일 분리 (`minilog-graphql-with-docker`)

> 마지막 6단계는 완성된 Spring Boot 앱을 **어디서나 똑같이 실행되는 Docker 컨테이너로 패키징**하고, 개발(`dev`)과 운영(`prod`) 환경을 안전하게 분리하는 과정입니다.

---

## 1. 왜 멀티 스테이지(Multi-stage) `Dockerfile`을 쓸까?

교재 기본 예제처럼 `FROM openjdk:21-jdk-slim` 단일 이미지로 빌드하면 3가지 문제가 생깁니다.
1. `openjdk` 공식 Docker 이미지는 지원 종료(EOL)되어 보안 패치가 끊김 → 대신 **`eclipse-temurin`** 사용.
2. 최종 실행 이미지 안에 **JDK 컴파일러, Gradle 캐시, 소스 코드**까지 다 남아 이미지가 무겁고 공격 표면이 넓어짐.
3. 기본 계정인 **`root`**로 앱이 실행되어 취약점이 터지면 컨테이너 전체 권한을 탈취당함.

그래서 우리 [Dockerfile](../../minilog-graphql-with-docker/Dockerfile)은 **2단계(Multi-stage)**로 나눴습니다.

```text
[Stage 1: builder (eclipse-temurin:21-jdk-alpine)]
  gradlew + build.gradle + src 복사 → ./gradlew bootJar 실행 → app.jar 생성
                                                                    │
                                    app.jar 파일 딱 1개만 복사! ────┘
                                                                    ▼
[Stage 2: runtime (eclipse-temurin:21-jre-alpine)]
  비권한 유저(appuser) 생성 → USER appuser 전환 → java -jar /app/app.jar 실행
```

- **`.dockerignore`의 역할**: `.env`, `.git`, `build/`, `.gradle/`이 Docker 빌드 컨텍스트에 섞여 들어가지 않도록 차단해 **비밀번호 유출 방지 + 빌드 속도 향상**을 동시에 얻습니다.

---

## 2. `docker-compose.yml`은 무엇을 해줄까?

Spring Boot 앱 혼자서는 MySQL 없이 실행되지 않습니다. [docker-compose.yml](../../minilog-graphql-with-docker/docker-compose.yml)은 **MySQL 컨테이너 + 앱 컨테이너를 하나의 네트워크로 묶어 한 번에 띄워주는 설계도**입니다.

- `depends_on: mysql: condition: service_healthy`: MySQL 컨테이너가 단순히 "켜진" 게 아니라 `mysqladmin ping` 헬스체크에 응답해 **실제로 DB 연결을 받을 준비가 끝난 뒤** 앱을 기동합니다.
- `DB_URL: jdbc:mysql://mysql:3306/minilog_db`: 컨테이너 내부에서는 `localhost`가 아니라 Docker Compose 서비스 이름(`mysql`)이 호스트 주소가 됩니다.
- `${DB_PASSWORD:?...}` 문법: `.env`나 OS 환경 변수에 비밀번호가 비어 있으면 실수로 빈 비밀번호로 기동되지 않고 즉시 에러를 내며 멈춥니다(fail-fast).

---

## 3. `dev` vs `prod` 프로파일 차이

| 항목 | `application-dev.properties` (개발) | `application-prod.properties` (운영) |
|---|---|---|
| `spring.jpa.hibernate.ddl-auto` | `update` (편의성) | `validate` (임의 스키마 변경 차단) |
| `spring.jpa.show-sql` | `true` (디버깅용 SQL 출력) | `false` (로그 폭증·성능 저하 방지) |
| Swagger UI / OpenAPI | `enabled=true` | `enabled=false` + `SecurityConfig` 차단 |
| GraphiQL 콘솔 | `enabled=true` | `enabled=false` + `SecurityConfig` 차단 |

---

## 4. 스스로 점검해 보기
1. `builder` 스테이지에서는 `jdk` 이미지를 쓰고, `runtime` 스테이지에서는 `jre` 이미지를 쓰는 이유는 무엇인가요?
2. `Dockerfile`에 `USER appuser`를 추가하지 않으면 어떤 보안 위험이 있나요?
3. `docker-compose.yml`에서 `DB_URL`이 `localhost`가 아니라 `mysql`인 이유는 무엇인가요?
