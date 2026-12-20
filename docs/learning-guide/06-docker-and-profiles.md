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
- **이미지(Image) vs 컨테이너(Container) 차이**:
  - `docker build`는 **이미지(자바의 클래스/설계도)**만 생성하므로 Docker의 **Images 탭**(`docker images`)에 나타나고, 아직 실행 중이 아니라 **Containers 탭**(`docker ps`)에는 보이지 않습니다.
  - `docker run` 또는 `docker compose up -d`로 실행해야 **컨테이너(자바의 `new` 인스턴스)**가 생성되어 **Containers 탭**에 나타납니다.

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

## 4. 시크릿 관리 전략: 로컬(`.env`) → 운영(현업 방식)

DB 비밀번호, `JWT_SECRET`, OAuth2 클라이언트 키 같은 민감 정보는 **절대 Git 저장소나 Docker 이미지 안에 넣지 않습니다.**

### ① 우리 프로젝트의 구조 (`optional:file:.env`)
```properties
spring.config.import=optional:file:.env[.properties]
spring.datasource.password=${DB_PASSWORD}
jwt.secret=${JWT_SECRET}
```
- **로컬 개발**: 모듈 폴더의 `.env` 파일(Git `.gitignore` 및 Docker `.dockerignore`로 이중 차단)에서 값을 읽습니다.
  - **`.env.example`을 따로 두는 이유**: `.env`는 실제 비밀번호가 들어 있어 GitHub에 올릴 수 없으므로, 다른 팀원이나 새 PC에서 `git clone`했을 때 **어떤 환경 변수 이름이 필요한지 알려주는 빈 양식(체크리스트)**으로 `.env.example`만 공개합니다. 실제 테스트할 때는 `cp .env.example .env`로 복사한 뒤 `.env`에 실제 값을 채워 실행합니다.
- **운영 / CI / Docker**: `optional:` 키워드 덕분에 `.env` 파일이 없어도 오류 없이 넘어가며, **OS 환경 변수**에서 같은 이름(`${DB_PASSWORD}`, `${JWT_SECRET}`)을 자동으로 읽어옵니다.

### ② 현업에서의 시크릿 관리 3단계
| 단계 | 사용 환경 | 대표 도구 / 방식 |
|---|---|---|
| **1단계** | 소규모 · 스타트업 · CI/CD | **GitHub Actions Secrets**, **Docker / Kubernetes Secrets**, **AWS ECS / Cloud Run 환경 변수**로 컨테이너 기동 시 메모리에만 주입 |
| **2단계** | 클라우드 기반 현업 표준 | **AWS SSM Parameter Store**(Standard 무료), **AWS Secrets Manager**, **GCP Secret Manager**, **Azure Key Vault** (자동 키 교체·접근 감사 로그 지원) |
| **3단계** | 대규모 · 금융 · 엔터프라이즈 | **HashiCorp Vault**, **HSM(Hardware Security Module)**으로 동적 DB 계정 발급·중앙 접근 통제 |

> **핵심**: 우리 코드는 `optional:file:.env` + `${ENV_VAR}` 구조이므로, **자바 코드를 한 줄도 수정하지 않고** 로컬(`.env`)에서 운영(AWS SSM / Secrets Manager / K8s Secret)으로 그대로 전환할 수 있습니다.

---

## 5. AWS 배포를 위해 추가한 운영 필수 4종 (`minilog-graphql-with-docker`)
1. **Flyway 스키마 마이그레이션 (`V1__init_minilog_schema.sql`)**: 새 RDS에 `prod`(`ddl-auto=validate`)로 처음 배포해도 6개 테이블(`users`, `user_roles`, `articles`, `follows`, `refresh_tokens`, `revoked_tokens`)을 자동 생성·검증.
2. **헬스체크 (`/actuator/health`)**: AWS ALB / ECS / App Runner가 서버 생존 여부를 확인할 수 있도록 `spring-boot-starter-actuator`의 `health`만 노출하고 `SecurityConfig`에서 `permitAll()` 허용.
3. **ALB HTTPS 프록시 헤더 (`server.forward-headers-strategy=framework`)**: ALB(HTTPS) → 앱(HTTP) 환경에서 OAuth2 `{baseUrl}`이 `https://`로 정확히 생성되고 쿠키 `Secure` 속성이 유지되도록 설정.
4. **환경 변수 기반 CORS (`CORS_ALLOWED_ORIGINS`)**: S3/CloudFront/Vercel 등 분리된 프론트엔드 도메인만 안전하게 허용.

---

## 6. 스스로 점검해 보기
1. `builder` 스테이지에서는 `jdk` 이미지를 쓰고, `runtime` 스테이지에서는 `jre` 이미지를 쓰는 이유는 무엇인가요?
2. `Dockerfile`에 `USER appuser`를 추가하지 않으면 어떤 보안 위험이 있나요?
3. `docker-compose.yml`에서 `DB_URL`이 `localhost`가 아니라 `mysql`인 이유는 무엇인가요?
4. `application.properties`에 `optional:file:.env[.properties]`를 쓰는 이유는 무엇이며, 운영에서는 `.env` 대신 무엇을 쓰나요?
