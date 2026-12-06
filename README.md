# Todo In-Memory

Spring Boot와 Java로 만드는 인메모리 Todo 애플리케이션 학습 프로젝트입니다. 현재는 애플리케이션 및 계층별 패키지의 초기 스캐폴드이며, Todo CRUD 기능은 아직 구현되지 않았습니다.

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

애플리케이션은 기본적으로 `http://localhost:8080`에서 실행됩니다. API 문서 UI는 `http://localhost:8080/swagger-ui/index.html`에서 확인할 수 있습니다. 아직 컨트롤러 엔드포인트는 구현되지 않았습니다.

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

`main`은 안정 및 배포 브랜치로 보호하고, `dev`는 일상적인 개발 브랜치로 사용합니다. 이 학습 프로젝트에서는 별도의 기능 브랜치를 만들지 않고 `dev`에 직접 커밋한 뒤 푸시합니다. 변경을 검증하고 릴리스할 준비가 되면 GitHub에서 `dev`를 대상으로 `main`에 PR을 열고, CI와 검토를 통과한 뒤 병합합니다. `main`에는 직접 커밋하거나 푸시하지 않습니다.

```bash
git switch dev
# 변경 작업 후
cd todo-in-memory
./gradlew check
cd ..
git add path/to/changed-file
git commit -m "feat(todo): 할 일 기능 추가"
git push -u origin dev
```

`dev`를 처음 원격에 푸시할 때는 `-u`로 upstream을 설정하고, 이후에는 `git push`를 사용하면 됩니다. 커밋 메시지와 PR 작성 규칙은 [CONTRIBUTING.md](CONTRIBUTING.md)를 참고하세요.