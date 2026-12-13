# 팀 협업을 위한 실무 Git 명령어 & 충돌 대응 가이드

이 문서는 여러 명이 함께 개발하는 팀 프로젝트에서 충돌(Conflict)을 예방하고, 문제가 생겼을 때 안전하게 복구하기 위한 핵심 Git 명령어 정리입니다. 저장소의 브랜치·커밋·PR 규칙은 [CONTRIBUTING.md](../CONTRIBUTING.md)를 참고하세요.

---

## 1. 상태 확인 및 일상 동기화

작업 시작 전후로 원격 저장소 상태를 먼저 확인하는 습관이 충돌을 가장 많이 줄여줍니다.

```bash
# 현재 브랜치, 수정/추적되지 않은 파일 확인
git status
git status --short

# 로컬/원격 브랜치 및 추적 관계 확인
git branch -vv

# 최근 커밋 이력을 한 줄 그래프로 확인
git log --oneline --graph --decorate -n 10

# 원격 최신 정보 가져오기 + 삭제된 원격 브랜치 정리 (작업 디렉터리는 변경 안 함)
git fetch --prune

# 현재 브랜치(예: dev)를 유지한 채 로컬 main만 원격 main과 동기화
git fetch origin main:main

# 현재 체크아웃된 브랜치를 충돌 없이 fast-forward로만 최신화
git pull --ff-only
```

---

## 2. 브랜치 작업 및 임시 저장 (`switch`, `stash`)

팀 프로젝트에서는 기능 단위로 브랜치를 분리해 작업하고, 작업 도중 급하게 브랜치를 옮겨야 할 때는 `stash`를 사용합니다.

```bash
# 최신 main(또는 dev) 기준으로 새 기능 브랜치 생성 및 이동
git switch -c feat/jwt-auth

# 기존 브랜치로 이동
git switch dev

# 병합 완료된 로컬 브랜치 안전 삭제 (-d는 미병합 시 삭제 거부)
git branch -d feat/jwt-auth

# 작업 중인 변경 사항 임시 저장 / 목록 확인 / 복원
git stash push -m "작업 내용 메모"
git stash list
git stash pop
```

---

## 3. 커밋 작성 및 수정 (`add`, `commit`, `amend`)

```bash
# 변경 내용 확인 후 필요한 파일만 스테이징
git diff
git add <file-path>

# 스테이징된 내용 확인
git diff --staged

# Conventional Commits 형식으로 커밋
git commit -m "feat(minilog-jpa-with-auth): JWT 발급 및 검증 유틸 구현"
```

### `git commit --amend` 사용 기준
- **사용 가능**: **아직 원격에 푸시하지 않은 로컬 커밋**의 메시지를 고치거나 누락된 파일을 합칠 때
  ```bash
  git add README.md
  git commit --amend -m "docs: README 및 로드맵 갱신"
  ```
- **사용 금지**: **이미 공유 브랜치(`main`, `dev`, 공용 PR)에 푸시한 커밋**
  - 이미 푸시된 커밋을 `amend`하면 커밋 해시가 바뀌어 `force push`가 필요해지고 팀원 히스토리와 충돌합니다. 이때는 **새 커밋을 추가**하세요.

---

## 4. 충돌(Conflict) 해결 절차

같은 파일의 같은 영역을 두 브랜치가 서로 다르게 수정하면 병합 시 충돌이 발생합니다.

### 방법 A: `merge`로 최신 변경 반영 (가장 안전, 팀 공용 브랜치 권장)
```bash
# 1. 원격 최신 상태 가져오기
git fetch --prune

# 2. 내 작업 브랜치에 최신 dev(또는 main) 병합
git merge origin/dev
```

### 방법 B: `rebase`로 커밋 이력 일렬 정렬 (개인 기능 브랜치, 푸시 전 권장)
```bash
git fetch --prune
git rebase origin/dev
```

### 충돌 발생 시 해결 순서
1. `git status`로 `both modified:` 표시된 충돌 파일 확인
2. 파일을 열어 충돌 마커를 정리하고 최종 코드만 남김
   ```text
   <<<<<<< HEAD
   내 브랜치의 코드
   =======
   가져온 브랜치(origin/dev)의 코드
   >>>>>>> origin/dev
   ```
3. 테스트/빌드로 정상 동작 확인 후 해결 표시 및 완료
   ```bash
   git add <충돌 해결한 파일>

   # merge 중이었다면:
   git commit

   # rebase 중이었다면:
   git rebase --continue
   ```
4. 중간에 취소하고 충돌 이전 상태로 돌아가고 싶다면:
   ```bash
   git merge --abort
   # 또는
   git rebase --abort
   ```

---

## 5. 실수 복구 (`restore`, `reset` vs `revert`, `reflog`)

| 상황 | 명령어 | 특징 / 주의사항 |
|---|---|---|
| 수정한 파일 변경 취소 (커밋 전) | `git restore <file>` | 워킹 트리 변경을 마지막 커밋 상태로 되돌림 (복구 불가 주의) |
| `git add` 취소 (스테이징 해제) | `git restore --staged <file>` | 파일 수정 내용은 유지하고 스테이징만 해제 |
| **푸시 전** 로컬 커밋 되돌리기 | `git reset --soft HEAD~1` | 커밋만 취소하고 변경 내용은 스테이징 상태 유지 |
| **푸시 후** 원격 커밋 되돌리기 | `git revert <commit-hash>` | 기존 이력을 유지한 채 반대 변경 커밋을 새로 생성 (협업 안전) |
| 실수로 `reset`/브랜치 삭제했을 때 | `git reflog` | HEAD 이동 기록을 보고 이전 커밋 해시로 복구 가능 |

---

## 6. 팀 협업에서 자주 발생하는 사고 예방법

1. **`main`/`dev`에 직접 강제 푸시(`git push --force`) 금지** — 개인 기능 브랜치에서 `rebase` 후 불가피할 때만 `--force-with-lease` 사용.
2. **시크릿 파일(`.env`, 키 파일) 커밋 전 반드시 `git status` 확인** — 실수로 커밋 후 푸시했다면 즉시 키를 폐기·재발급해야 합니다.
3. **PR 올리기 전 최신 기준 브랜치 반영** — 작업이 길어질수록 하루 1회 이상 `git fetch` 후 최신 변경을 반영하면 대규모 충돌을 피할 수 있습니다.
4. **관련 없는 변경 섞지 않기** — 기능 구현(`feat`), 포맷팅(`style`), 문서(`docs`)를 분리하면 리뷰와 충돌 해결이 훨씬 쉬워집니다.
