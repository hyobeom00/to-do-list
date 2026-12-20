# 8편. AWS EC2 실전 배포 트러블슈팅 완전 정복 (Windows → EC2 Ubuntu + Docker Compose)

> 이 문서는 `minilog-graphql-with-docker` 모듈을 **AWS EC2(Ubuntu LTS)에 직접 배포하면서 실제로 겪고 해결한 12가지 트러블슈팅 사례**를 초보자 눈높이로 상세히 정리한 기록입니다.
> 모든 계정 식별자·IP·키 파일명·비밀값은 보안상 마스킹(`<EC2-퍼블릭-IP>`, `<키이름>.pem` 등) 처리했습니다.

---

## 0. 전체 배포 흐름 한눈에 보기

```text
[로컬 Windows PowerShell]
  1. .pem 키 파일 권한 제한 (icacls.exe)
  2. SSH 접속 (ubuntu@<EC2-퍼블릭-DNS>)
          │
          ▼
[AWS EC2 (Ubuntu LTS, t3.micro)]
  3. EBS 루트 볼륨 확장 (8 GiB → 20 GiB: 콘솔 수정 + growpart + resize2fs)
  4. Swap 2GB 확인 + Docker 공식 패키지(docker-ce, docker-compose-plugin) 정리·설치
  5. Git 클론 → .env 시크릿 생성(openssl rand -base64 32, chmod 600)
  6. docker-compose.yml 포트/보안 점검 → docker compose up -d --build
          │
          ▼
[외부 접속 & 보안 경계 검증 (로컬 PC → EC2 :8080)]
  7. /actuator/health (200 UP), /actuator (401), /graphql 무토큰 (401) 확인
```

---

## Case 1. Windows PowerShell에서 `chmod 400` 불가 & `icacls` 함정 2가지

### 증상
1. Linux/macOS 가이드대로 `chmod 400 <키이름>.pem`을 입력했더니:
   ```text
   chmod: 'chmod' 용어는 cmdlet, 함수, 스크립트 파일 또는 실행 프로그램의 이름으로 인식되지 않습니다.
   ```
2. Windows용 `icacls.exe`로 권한을 바꿨는데도 SSH 접속 시:
   ```text
   Load key ".\<키이름>.pem": Permission denied
   ```

### 원인
- `chmod`는 Linux/macOS 명령어이며, Windows PowerShell에서는 파일 권한 도구인 `icacls.exe`를 사용해야 합니다.
- SSH는 프라이빗 키(`.pem`) 파일이 다른 사용자에게 열려 있으면 보안상 접속을 거부(`UNPROTECTED PRIVATE KEY FILE`)하지만, 반대로 **본인 계정의 읽기 권한마저 사라지면** `Load key ...: Permission denied`가 발생합니다.
- 실제 실행에서 발생한 **함정 2가지**:
  1. **명령 순서 함정**: `/grant:r`을 먼저 주고 `/inheritance:r`을 나중에 실행하거나 중간에 권한이 꼬이면 본인 읽기 권한이 사라질 수 있습니다. **반드시 `/reset` → `/inheritance:r` → `/grant:r` 순서**로 상속을 먼저 끊고 본인 읽기 권한을 부여해야 합니다.
  2. **`$env:USERNAME` 빈 값 함정**: 세션에 따라 `$env:USERNAME`이 비어 있으면 권한이 `<컴퓨터이름>\:(R)`처럼 **사용자 이름 없이** 등록되어 정작 본인 계정이 키를 읽지 못합니다. `whoami` 명령은 `<컴퓨터이름>\<사용자이름>` 전체 문자열을 정확히 반환하므로 `$(whoami)`를 쓰는 것이 안전합니다.

### 해결 방법 (Windows PowerShell)
```powershell
# 1. .pem 파일이 있는 폴더로 이동
cd C:\Users\<사용자이름>\Downloads

# 2. 현재 계정 이름 확인 (예: DESKTOP-XXX\<사용자이름>)
whoami

# 3. 권한 초기화 → 상속 제거 → 본인에게만 읽기(R) 권한 부여
icacls.exe .\<키이름>.pem /reset
icacls.exe .\<키이름>.pem /inheritance:r
icacls.exe .\<키이름>.pem /grant:r "$(whoami):(R)"

# 4. 정상 적용 확인 (본인 계정 한 줄만 :(R)로 표시되어야 함)
icacls.exe .\<키이름>.pem
```

> **참고: `.pem` 파일을 더블클릭할 필요가 없는 이유**
> `.pem` 파일은 실행하거나 앱으로 여는 파일이 아니라 `ssh -i` 옵션에 경로만 넘겨주는 인증서 파일입니다. "어떤 앱으로 열까요?" 창이 뜨면 그냥 닫으시면 됩니다. 내용이 정상인지 눈으로만 확인할 때는 메모장으로 열되, **절대 수정하거나 저장하지 마세요**(줄바꿈·인코딩이 바뀌면 키가 손상됩니다).

---

## Case 2. SSH `Permission denied (publickey)` — AMI별 기본 사용자 이름 차이

### 증상
```text
ec2-user@<EC2-퍼블릭-DNS>: Permission denied (publickey).
```

### 원인
네트워크 연결(22번 포트)은 성공했지만, **서버가 SSH 인증을 거부**한 상태입니다. AWS EC2는 선택한 OS 이미지(AMI)마다 기본 리눅스 사용자 이름이 다릅니다. Ubuntu 인스턴스에 Amazon Linux용 `ec2-user`로 접속하면 반드시 실패합니다.

| AMI (운영체제) | 기본 SSH 사용자 이름 |
|---|---|
| **Ubuntu** (24.04 / 26.04 LTS 등) | **`ubuntu`** |
| Amazon Linux 2023 / 2 | `ec2-user` |
| Debian | `admin` |

### SSH 오류 4종 한눈에 구분하기
| 오류 메시지 | 의미 | 1차 확인 대상 |
|---|---|---|
| `Connection timed out` | 패킷이 서버에 도달하지 못함 | 보안 그룹 22번 포트(내 IP 허용), 퍼블릭 IP 유무 |
| `UNPROTECTED PRIVATE KEY FILE` | `.pem` 파일 권한이 너무 열려 있음 | `icacls`(Windows) / `chmod 400`(Linux/WSL) |
| `Load key "...": Permission denied` | 로컬 PC에서 본인 계정이 `.pem`을 못 읽음 | `icacls`로 본인 `:(R)` 권한 재설정 (`$(whoami)`) |
| `Permission denied (publickey)` | 서버가 사용자 이름 또는 키를 거부 | 사용자 이름(`ubuntu`), 인스턴스 생성 시 선택한 키 페어 일치 여부 |

### 해결 방법
```powershell
ssh -i ".\<키이름>.pem" ubuntu@<EC2-퍼블릭-DNS>
```
처음 접속 시 호스트 신뢰 여부를 물으면 `yes`를 입력합니다. 프롬프트가 `ubuntu@ip-172-31-x-x:~$`로 바뀌면 EC2 내부 접속 성공입니다.

---

## Case 3. EC2 연결 방식 3가지 비교 & 브라우저 연결 실패 원인

AWS 콘솔의 **인스턴스 연결** 화면에는 3가지 접속 탭이 있습니다.

| 방식 | 22번 포트 필요 | `.pem` 키 필요 | 특징 |
|---|---|---|---|
| **SSH 클라이언트** | 필요 (내 IP) | 필요 | 로컬 PowerShell/WSL에서 직접 접속. 가장 범용적 |
| **EC2 Instance Connect** (브라우저) | 필요 (AWS 서비스 IP 대역) | 불필요 | 브라우저에서 바로 접속. 보안 그룹이 Instance Connect IP 대역을 막으면 실패 |
| **Session Manager** (SSM) | **불필요** | **불필요** | 인바운드 22번 포트를 아예 닫아도 접속 가능 + 감사 로그 기록(현업 권장) |

브라우저 탭(EC2 Instance Connect)에서 `"SSH 연결을 설정하지 못했습니다"` 오류가 나더라도, 보안 그룹에 **내 IP → TCP 22** 규칙이 열려 있다면 로컬 PowerShell SSH 접속은 문제없이 동작합니다.

---

## Case 4. AWS CloudShell에서 `docker compose` 실행 시 `unknown shorthand flag: 'd'`

### 증상
```text
~ $ docker compose up -d --build
unknown shorthand flag: 'd' in -d
...
--config string Location of client config files (default "/home/cloudshell-user/.docker")
```

### 원인
명령 자체는 맞았지만 **EC2 서버가 아니라 AWS CloudShell에서 실행**했기 때문입니다.
- CloudShell은 AWS 콘솔에서 임시로 띄워주는 관리용 셸이며, 저장 공간이 작고 `docker compose` v2 플러그인이 설치되어 있지 않아 `-d`를 `docker` 자체의 알 수 없는 옵션으로 해석했습니다.

### 프롬프트로 "내가 지금 어디에 있는지" 확인하는 습관
| 터미널 프롬프트 | 현재 위치 | 용도 |
|---|---|---|
| `PS C:\Users\<사용자이름>>` | 내 Windows PC (로컬) | SSH 접속 명령 실행, 외부에서 EC2로 HTTP 테스트 |
| `~ $` (`/home/cloudshell-user`) | AWS CloudShell (임시) | AWS CLI 간단 조회용 (배포 용도 X) |
| **`ubuntu@ip-172-31-x-x:~$`** | **AWS EC2 서버 내부** | **디스크 확장, Docker 설치, Git 클론, `docker compose up`** |

---

## Case 5. EBS 루트 볼륨 확장 (8 GiB → 20 GiB) — 콘솔 수정만으로는 부족한 이유

### 증상
- 초기 EC2의 루트 디스크가 `6.7G` 중 `4.8G` 사용(`1.9G` 남음)이라 Docker 이미지 빌드 시 용량 부족 위험이 있었습니다.
- AWS 콘솔에서 EBS 볼륨 크기를 `20 GiB`로 수정했는데도 EC2 안에서 `df -h /`를 치면 여전히 `6.7G`로 표시되었습니다.

### 원인 — Linux 스토리지 3계층 구조
클라우드 디스크 용량을 늘릴 때는 **3단계를 모두 확장**해야 OS가 새 공간을 인식합니다.

```text
1단계: 물리/가상 디스크 (EBS 볼륨, /dev/nvme0n1)     ← AWS 콘솔 '볼륨 수정'으로 20G 확장
2단계: 파티션 (/dev/nvme0n1p1)                       ← growpart 명령으로 확장
3단계: 파일시스템 (ext4 또는 xfs, / 마운트)           ← resize2fs(ext4) 또는 xfs_growfs(xfs)로 확장
```

### 해결 방법 (EC2 내부)
```bash
# 1. 디스크·파티션·파일시스템 타입 확인
lsblk
df -hT /

# 2. 파티션 확장 (디스크 이름과 파티션 번호 1 사이에 공백 필수!)
sudo growpart /dev/nvme0n1 1

# 3. 파일시스템 확장 (ext4 기준; xfs라면 sudo xfs_growfs / 사용)
sudo resize2fs /dev/nvme0n1p1

# 4. 최종 용량 확인 (Size ~19G, Avail 14G 이상이면 성공)
df -h /
```

> **실무 주의사항**
> - EBS 볼륨은 **늘릴 수만 있고 줄일 수는 없으며**, 한 번 수정하면 **약 6시간 동안 재수정이 제한**됩니다.
> - 콘솔에서 볼륨 상태가 `optimizing` 또는 `in-use`가 된 뒤에 `growpart`를 실행해야 합니다. 아직 반영 전이면 `NOCHANGE`가 나올 수 있으니 10~20초 후 다시 실행합니다.

---

## Case 6. Ubuntu `docker.io` vs Docker 공식 `docker-ce` APT 패키지 충돌

### 증상
이미 Docker 공식 설치 스크립트(`get.docker.com`)로 `docker-ce`와 `docker-compose-plugin`이 설치된 상태에서, Ubuntu 기본 저장소 패키지(`docker.io`, `docker-compose-v2`)를 추가로 설치하려 하자 `dpkg` 충돌이 발생했습니다.
```text
dpkg: error processing archive .../docker-compose-v2...deb (--unpack):
 trying to overwrite '/usr/libexec/docker/cli-plugins/docker-compose',
 which is also in package docker-compose-plugin
Error: Sub-process /usr/bin/dpkg returned an error code (1)
```

### 원인
Ubuntu에서 Docker를 설치하는 경로는 두 가지이며, **둘을 섞어 설치하면 같은 파일 경로를 덮어쓰려다 충돌**합니다.
- **Ubuntu 저장소 패키지**: `docker.io` + `docker-compose-v2`
- **Docker 공식 저장소 패키지 (권장)**: `docker-ce` + `docker-ce-cli` + `containerd.io` + `docker-compose-plugin`

### 해결 방법 (공식 패키지 한쪽으로 깔끔하게 통일)
```bash
# 1. 충돌 패키지(Ubuntu 저장소판) 제거 및 dpkg 상태 복구
sudo apt remove -y docker.io docker-compose-v2 docker-doc docker-compose podman-docker containerd runc
sudo dpkg --configure -a
sudo apt --fix-broken install -y
sudo apt autoremove -y

# 2. Docker 공식 패키지 재설치
sudo apt update
sudo apt install -y docker-ce docker-ce-cli containerd.io docker-compose-plugin docker-buildx-plugin

# 3. Docker 데몬 활성화 및 현재 사용자를 docker 그룹에 추가
sudo systemctl enable --now docker
sudo usermod -aG docker $USER
```

### 꼭 알아둘 2가지
1. **`exit` 후 SSH 재접속 필수**: `usermod -aG docker $USER`는 **새 로그인 세션부터 적용**됩니다. 재접속하지 않고 `docker compose`를 실행하면 `permission denied while trying to connect to the Docker daemon socket` 오류가 납니다.
2. **패키지명 vs 명령어 구분**: `docker-compose-plugin`은 APT 패키지 이름이고, 실제 터미널에서 실행하는 명령어는 공백이 들어간 **`docker compose version`**입니다.

---

## Case 7. 로컬 Windows Docker와 EC2 Docker 혼동

### 증상
EC2에 컨테이너를 띄웠는지 확인하려고 `docker ps`를 쳤는데, 예상과 다른 로컬 개발용 컨테이너(`minilog-mysql`)가 보였습니다.

### 원인
SSH 접속을 끊고 나온 **로컬 Windows PowerShell**에서 `docker ps`를 실행했기 때문입니다. 로컬 PC의 Docker Desktop과 AWS EC2의 Docker 데몬은 완전히 별개의 서버입니다. 항상 프롬프트가 `ubuntu@ip-172-31-x-x:~$`인지 확인한 뒤 배포 명령을 실행해야 합니다.

---

## Case 8. `docker-compose.yml` YAML 문법 오류 & 포트 `3307` 충돌

### 증상
1. `nano`로 `docker-compose.yml`을 수정한 뒤 실행하자 YAML 파싱 오류 발생:
   ```text
   yaml: line 3: mapping values are not allowed in this context
   ```
2. 포트 설정을 수정한 뒤 다시 실행하자 포트 바인딩 충돌 발생:
   ```text
   Bind for 0.0.0.0:3307 failed: port is already allocated
   ```

### 원인
1. YAML은 들여쓰기(스페이스 2칸)와 콜론(`:`) 위치에 매우 민감합니다. `nano` 편집 중 줄이 합쳐지거나 들여쓰기가 어긋나면 문법 오류가 납니다.
2. `mysql` 서비스에 들어가야 할 포트 매핑(`"127.0.0.1:3307:3306"`)이 실수로 `app` 서비스에도 중복/오입력되어 같은 호스트 포트 `3307`을 두 컨테이너가 동시에 열려고 했습니다.

### 해결 방법 & 보안 핵심 원칙
```bash
# 1. 꼬인 파일을 Git 원본으로 즉시 복구
git checkout -- docker-compose.yml

# 2. 수정 후 실행 전에 문법 사전 검증 (에러가 없으면 OK 출력)
docker compose config > /dev/null && echo OK
```

각 서비스의 올바른 포트 매핑은 다음과 같습니다.
- **`mysql` 서비스**: `"127.0.0.1:3307:3306"`
  - 앞에 `127.0.0.1:`을 붙이면 **EC2 자기 자신(로컬호스트)에서만 접근 가능**하고, 외부 인터넷에서는 원천 차단됩니다.
  - AWS 보안 그룹에서도 `3306`/`3307` 포트는 **절대 인바운드에 열지 않습니다.**
- **`app` 서비스**: `"8080:8080"`
  - 같은 `docker-compose.yml` 내부 네트워크에서 `app` 컨테이너가 MySQL에 접속할 때는 호스트 포트(`3307`)가 아니라 **컨테이너 서비스 이름과 내부 포트(`jdbc:mysql://mysql:3306/minilog_db`)**를 그대로 사용합니다.

---

## Case 9. 앱 컨테이너 `Exited (1)` — `Illegal base64 character 2d` (`JWT_SECRET` 미교체)

### 증상
`docker compose ps`에서 `mysql`은 `healthy`인데 `app` 컨테이너만 `Exited (1)`로 종료되었습니다. `docker compose logs app`을 확인하니 다음 예외가 발생했습니다.
```text
BeanCreationException: Error creating bean with name 'httpCookieOAuth2AuthorizationRequestRepository':
IllegalArgumentException: Illegal base64 character 2d
```

### 원인
- ASCII 코드 `0x2d`는 **하이픈(`-`)** 문자입니다.
- `.env.example`을 복사한 직후 `JWT_SECRET`에 예시 문구(`replace-with-base64-encoded-256bit-local-jwt-secret`)가 그대로 남아 있었고, 애플리케이션 기동 시 `JWT_SECRET`을 Base64로 디코딩하는 과정에서 하이픈(`-`) 때문에 실패했습니다.

### 해결 방법
```bash
# 1. 안전한 256비트(32바이트) Base64 랜덤 비밀키 생성 및 .env 안전 치환
NEW_SECRET=$(openssl rand -base64 32)
sed -i "s|^JWT_SECRET=.*|JWT_SECRET=${NEW_SECRET}|" .env

# 2. 비밀값을 화면에 출력하지 않고 형식(Base64, 40자 이상)만 검증
grep -E '^JWT_SECRET=[A-Za-z0-9+/=]{40,}$' .env > /dev/null && echo "JWT_SECRET OK"

# 3. 소유자만 읽고 쓸 수 있도록 파일 권한 제한
chmod 600 .env

# 4. 컨테이너 재생성 (중요: restart가 아니라 up -d!)
docker compose up -d
```

> **실무 핵심 팁: `docker compose restart` vs `docker compose up -d`**
> `.env` 파일을 수정한 뒤 `docker compose restart`만 하면 **기존 컨테이너에 이미 주입된 옛날 환경 변수가 그대로 유지**됩니다. `.env` 변경 사항을 반영하려면 반드시 **`docker compose up -d`**(또는 `--force-recreate`)로 컨테이너를 다시 생성해야 합니다.

---

## Case 10. EC2 Ubuntu에서 `Invoke-WebRequest` 실행 오류 — OS별 HTTP 테스트 도구

### 증상
EC2 SSH 터미널(Ubuntu Linux)에서 Windows PowerShell 명령인 `Invoke-WebRequest`를 입력해 `command not found` 오류가 발생했습니다.

### 해결 방법 — 실행 위치에 맞는 도구 쓰기
1. **EC2 내부(Ubuntu Linux)에서 로컬 확인**: `curl` 사용
   ```bash
   curl -i http://localhost:8080/actuator/health
   ```
2. **내 Windows PC(별도 PowerShell 창)에서 외부 접속 확인**: `Invoke-WebRequest` 또는 `curl.exe` 사용
   ```powershell
   Invoke-WebRequest -Uri "http://<EC2-퍼블릭-IP>:8080/actuator/health"
   ```
   - EC2 안에서 `localhost:8080`이 성공하더라도, **보안 그룹(8080 포트 내 IP 허용)**이나 퍼블릭 IP가 제대로 작동하는지 확인하려면 반드시 **외부(내 PC)**에서 요청을 보내봐야 합니다.

---

## Case 11. 배포 성공 후 보안 경계 & 헬스체크 검증 결과 해석

외부 Windows PowerShell에서 실제 EC2 퍼블릭 IP(`:8080`)로 요청했을 때, 다음 응답이 모두 확인되면 운영 프로파일(`prod`)과 보안 경계가 정상 작동하는 것입니다.

| 요청 | 기대 응답 | 의미 |
|---|---|---|
| `GET /actuator/health` | **`200 OK`** (`{"status":"UP"}`) | 앱과 DB(Flyway 포함)가 정상 기동 중. 로드밸런서 헬스체크용 최소 정보만 공개 |
| `GET /actuator` | **`401 Unauthorized`** | 전체 액추에이터 엔드포인트 목록은 외부에 숨겨짐 |
| `POST /graphql` (토큰 없음) | **`401 Unauthorized`** (`{"message":"Unauthorized"}`) | Spring Security JWT 인증 필터가 비인가 요청을 정상 차단 |
| `GET /swagger-ui/index.html` | **`401`** 또는 **`404`** | `prod` 프로파일에서 API 문서 UI 노출 차단 확인 |

> **네트워크 보안 경계 확인**
> - 보안 그룹 인바운드: `22`(SSH), `8080`(App) 모두 **내 IP(`/32`)만 허용** (`0.0.0.0/0` 오픈 금지)
> - 데이터베이스 포트(`3306`/`3307`): 보안 그룹에 열지 않음 + `127.0.0.1` 바인딩으로 외부 접근 이중 차단

---

## Case 12. 로그·터미널 화면 공유 시 보안 기준 (공개 가능 vs 절대 금지)

트러블슈팅 중 질문하거나 블로그·GitHub에 기록할 때 아래 기준을 반드시 지킵니다.

| 구분 | 항목 예시 | 공유 가능 여부 | 이유 |
|---|---|---|---|
| **비민감 정보** | Ubuntu 환영 배너, OS/커널 버전, CPU/메모리 사용량, VPC 프라이빗 IP(`172.31.x.x`), 오류 스택 트레이스(비밀값 제외) | **가능** | 단독으로 외부 접속이나 인증에 사용할 수 없는 정보 |
| **민감/식별 정보** | `.pem` 프라이빗 키 파일·내용, `.env` 내용(`DB_PASSWORD`, `JWT_SECRET` 등), AWS Access Key/Secret Key/세션 토큰 | **절대 금지** | 유출 즉시 서버 탈취 또는 클라우드 과금 사고로 직결 |
| **계정/인프라 식별자** | 퍼블릭 IP / 퍼블릭 DNS, 내 집 IP(`/32`), 인스턴스 ID(`i-...`), 볼륨 ID(`vol-...`), 보안 그룹 ID(`sg-...`), AWS 계정 ID | **마스킹 권장** | 공개 저장소·문서에 올릴 때는 `<EC2-퍼블릭-IP>` 등으로 치환 |

---

## 요약: 다음 클라우드 배포 때 바로 써먹는 6가지 체크리스트

1. **프롬프트 확인**: 로컬 PC(`PS C:\...`), CloudShell(`~ $`), EC2(`ubuntu@ip-...`)를 항상 구분한다.
2. **Windows `.pem` 권한**: `icacls`는 `/reset` → `/inheritance:r` → `/grant:r "$(whoami):(R)"` 순서로 실행한다.
3. **EBS 디스크 확장**: 콘솔 용량 수정 후 반드시 `growpart` + `resize2fs`(또는 `xfs_growfs`)까지 마친다.
4. **Docker 패키지 일관성**: `docker-ce` + `docker-compose-plugin` 한쪽만 쓰고, `docker` 그룹 추가 후 `exit`로 재접속한다.
5. **`.env` 변경 반영**: `JWT_SECRET`은 `openssl rand -base64 32`로 생성하고, `chmod 600 .env` 후 `docker compose up -d`로 컨테이너를 재생성한다.
6. **실습 종료 후 정리**: 학습이 끝나면 EC2를 중지(Stop)가 아닌 **종료(Terminate)**하고, 남은 EBS 볼륨·보안 그룹·키 페어가 없는지 확인해 불필요한 비용을 막는다.
