# Todo In-Memory

Spring Boot와 Java로 만드는 인메모리 Todo 애플리케이션 학습 프로젝트입니다. Todo 생성·조회·수정·삭제 API와 Swagger 문서를 제공합니다. 데이터는 메모리에 저장되므로 애플리케이션을 재시작하면 초기화됩니다.

## 기술 스택

- Java 21
- Spring Boot 3.3.1
- Gradle Wrapper 8.8
- Springdoc OpenAPI

## 시작하기

Java 21이 설치되어 있는지 확인한 뒤 앱 디렉터리에서 실행합니다.

```bash
cd todo-in-memory
./gradlew bootRun
```

애플리케이션은 기본적으로 `http://localhost:8080`에서 실행됩니다. API 문서 UI는 `http://localhost:8080/swagger-ui/index.html`에서 확인할 수 있습니다. Todo API 기본 경로는 `/api/todos/v1`이며, 전체·단건 조회(`GET`), 생성(`POST`), 수정(`PUT`), 삭제(`DELETE`)를 지원합니다.

## 테스트 및 검증

```bash
cd todo-in-memory
./gradlew test
./gradlew check
```

GitHub Actions는 Java 21 환경에서 `./gradlew check`를 실행합니다.

## 프로젝트 구조

```text
.
├── .github/
│   ├── PULL_REQUEST_TEMPLATE.md
│   └── workflows/ci.yml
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
├── CONTRIBUTING.md
└── README.md
```

## 기여 및 Git 규칙

브랜치, 커밋 메시지, PR 규칙은 [CONTRIBUTING.md](CONTRIBUTING.md)를 참고하세요. `main`은 안정 및 배포 브랜치, `dev`는 개발 통합 브랜치로 사용합니다. 기능 브랜치의 PR은 `dev`로 보내고, 릴리스 시 `dev`에서 `main`으로 PR을 보냅니다.