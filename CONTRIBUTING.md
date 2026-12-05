# 기여 가이드

## 브랜치

`main`은 안정 및 배포 브랜치이며 항상 검증 가능한 상태로 유지합니다. `dev`는 다음 릴리스에 포함할 변경을 통합하는 개발 브랜치입니다. 기능이나 수정은 최신 `dev`에서 분기한 짧고 설명적인 작업 브랜치에서 진행합니다.

```text
feat/<설명>
fix/<설명>
docs/<설명>
refactor/<설명>
test/<설명>
chore/<설명>
```

예: `feat/add-todo`, `fix/todo-validation`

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

- 기능 및 일반 수정 브랜치는 최신 `dev`를 기준으로 유지하고, 작업이 끝나면 `dev`를 대상으로 PR을 엽니다. 관련 없는 변경은 한 PR에 섞지 않습니다.
- 릴리스 준비가 끝나면 `dev`에서 `main`으로 PR을 열어 검토 및 CI 통과 후 병합합니다. 긴급 수정은 `main`에서 별도 `hotfix/<설명>` 브랜치를 만들어 처리한 뒤 `main`과 `dev`에 반영합니다.
- PR 템플릿의 변경 요약, 테스트 결과, 체크리스트를 작성합니다.
- 동작 변경에는 테스트를 추가하거나 수정하고, 병합 전에 아래 검증을 통과시킵니다.

```bash
cd todo-in-memory
./gradlew check
```

- 비밀 키, 비밀번호, 개인 환경 설정 파일은 커밋하지 않습니다.
- 리뷰와 CI 확인 후 PR을 병합하며 `main`과 `dev`에 직접 push하지 않습니다.

## GitHub 저장소 설정 권장사항

GitHub 저장소에서 `main`을 기본 브랜치로 지정하고 `Settings → Rules → Rulesets`(또는 `Branches`)에서 `main` 보호 규칙을 설정하세요. 직접 push를 금지하고 PR을 통한 병합 및 `CI / Verify` 상태 검사를 요구하면 안정 브랜치를 보호할 수 있습니다. 필요하면 동일한 규칙을 `dev`에도 적용해 모든 변경이 PR과 CI를 거치게 하세요. 보호 설정은 저장소 파일만으로 적용되지 않으며, 원격 저장소에서 별도로 설정해야 합니다.