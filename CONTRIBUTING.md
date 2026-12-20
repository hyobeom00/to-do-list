# 기여 가이드

## 브랜치

`main`은 안정 및 배포 브랜치이며 항상 검증 가능한 상태로 유지합니다. `dev`는 일상적인 개발 내용을 모으는 브랜치입니다. 이 학습 프로젝트에서는 별도의 기능 브랜치 대신 `dev`에서 직접 작업하고, 변경을 커밋한 뒤 원격에 푸시합니다. 여러 명이 동시에 작업하거나 변경 단위별 검토가 필요해지면 기능 브랜치를 도입할 수 있습니다.

## 커밋 메시지

커밋은 Conventional Commits 형식을 따릅니다.

```text
<type>(<scope>): <summary>
```

권장 타입은 `feat`, `fix`, `docs`, `style`, `refactor`, `test`, `chore`, `build`, `ci`, `perf`, `revert`입니다. 제목은 변경 내용을 구체적으로 설명하고 마침표는 붙이지 않습니다.

예:

```text
feat(todo): 할 일 등록 기능 추가
test(service): 완료 상태 변경 테스트 추가
docs: 실행 방법 설명
```

## Pull Request

- 개발 변경은 `dev`에 커밋하고 푸시하기 전에 테스트와 검증을 실행합니다. 관련 없는 변경은 한 커밋에 섞지 않습니다.
- 릴리스 준비가 끝나면 `dev`에서 `main`으로 PR을 열어 검토 및 CI 통과 후 병합합니다. `main`에는 직접 커밋하거나 푸시하지 않습니다.
- PR 템플릿의 변경 요약, 테스트 결과, 체크리스트를 작성합니다.
- 동작 변경에는 테스트를 추가하거나 수정하고, 병합 전에 변경한 모듈의 검증을 통과시킵니다.

```bash
cd <module-dir> # 예: todo-in-memory, todo-mysql, minilog-jpa, minilog-jpa-with-auth, minilog-graphql, minilog-graphql-with-docker
./gradlew check
```

- 비밀 키, 비밀번호, 개인 환경 설정 파일은 커밋하지 않습니다.

## GitHub Ruleset (`main`)

저장소의 `main` 대상 Ruleset은 `Active` 상태이며, 타깃 기준은 `Default`입니다. 현재 기본 브랜치는 `main`이고 bypass 목록은 비어 있습니다. 적용 중인 규칙은 다음과 같습니다.

- 병합 전에 Pull Request가 필요합니다.
- 병합 전에 PR 대화(conversation)를 모두 해결해야 합니다.
- 설정된 상태 검사가 통과해야 합니다.
- 브랜치 삭제와 force push가 제한됩니다.

이 Ruleset은 `main`을 보호하며, 현재 `dev`는 직접 커밋·푸시하는 개발 브랜치로 사용합니다. Ruleset 자체는 GitHub 저장소 설정에서 관리되며 이 문서만으로 설정이 변경되지는 않습니다.

## 참고 문서

- 팀 협업 시 자주 사용하는 Git 명령어와 충돌(Conflict)·복구 절차는 [docs/git-workflow.md](docs/git-workflow.md)를 참고하세요.