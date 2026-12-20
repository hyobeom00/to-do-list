# 7편. AWS 배포 완벽 가이드 — 방안 A(EC2 + Docker Compose)부터 방안 B(ECR + RDS + App Runner)까지

> 이 문서는 `minilog-graphql-with-docker` 모듈을 **AWS에 실제로 배포하는 전 과정**을 초보자 눈높이로 단계별 정리한 실습 가이드입니다.
> 먼저 **방안 A(EC2 + Docker Compose)**로 서버 배포의 기본 원리를 익힌 뒤, **방안 B(ECR + RDS + App Runner + SSM)**로 현업형 관리형 아키텍처까지 확장합니다.

---

## 0. 시작 전 필수 준비 — AWS 과금 사고 예방

AWS 실습에서 가장 중요한 첫 단계는 **예산 알림과 비용 규칙 확인**입니다.
1. AWS 콘솔 우측 상단에서 실습에 사용할 리전(예: 서울 `ap-northeast-2` 또는 시드니 `ap-southeast-2`)을 하나로 고정합니다.
2. **AWS Billing and Cost Management → Free Tier / Budgets(예산)**:
   - 신규 AWS Free 계정 플랜은 크레딧(6개월 또는 크레딧 소진 시까지) 기반으로 동작하며, 유료 플랜으로 업그레이드하기 전에는 요금이 청구되지 않습니다.
   - **Zero spend budget(제로 지출 예산)**을 만들어 이메일 알림을 등록합니다.
3. **비용 주의사항**:
   - **탄력적 IP(Elastic IP)**는 사용 중이든 유휴 상태든 요금이 부과되므로 이번 실습에서는 할당하지 않습니다.
   - 인스턴스를 **중지(Stop)**해도 EBS 볼륨 요금은 남습니다. 학습이 끝나면 반드시 **4장(리소스 정리 체크리스트)**대로 **종료(Terminate)**합니다.

---

## 1. 방안 A vs 방안 B 한눈에 비교

| 구분 | 방안 A: **EC2 + Docker Compose** | 방안 B: **ECR + RDS + App Runner (또는 ECS)** |
|---|---|---|
| **비유** | 빈 원룸 빌려 직접 가구(MySQL+앱) 들여놓기 | 풀옵션 레지던스(AWS가 백업·HTTPS·확장 관리) |
| **구조** | EC2 1대 안에 MySQL + 앱 컨테이너 동시 실행 | ECR(이미지) → App Runner/ECS(앱) → RDS(전용 DB) |
| **비용** | 프리티어 기준 거의 무료 ~ 월 몇 천 원 | 프리티어 초과 시 월 2~5만 원대 (실습 후 삭제 권장) |
| **학습 포인트** | Linux, SSH, Swap 메모리, 보안 그룹, Docker Compose | ECR, 관리형 RDS, SSM 시크릿, 자동 HTTPS, 헬스체크 |

---

## 2. 방안 A 실습: EC2 + Docker Compose 배포

```text
[내 브라우저 / Postman]
        │  HTTP :8080 (또는 HTTPS :443)
        ▼
[AWS EC2 (Ubuntu 24.04 LTS, t3.micro)]
  ├─ 보안 그룹(방화벽): 22(내 IP만), 8080(테스트), 80/443(HTTPS)
  ├─ Swap 2GB (1GB RAM에서 Docker Gradle 빌드 OOM 방지)
  └─ docker compose up -d
       ├─ minilog-mysql (mysql:8.0.32, 내부 네트워크 3306)
       └─ minilog-graphql-app (Spring Boot 3.5.16, 8080, non-root appuser)
```

### 2-1. 전용 보안 그룹 및 EC2 인스턴스 생성 (AWS 콘솔)
1. **EC2 → 보안 그룹 → 보안 그룹 생성** (기본 `default` 보안 그룹은 사용하지 않음):
   - 이름: `minilog-sg`
   - 인바운드 규칙:
     - SSH (`22`): 소스 **내 IP** (전 세계 `0.0.0.0/0` 오픈 금지!)
     - 사용자 지정 TCP (`8080`): 소스 **내 IP** (HTTP 평문 테스트 중 외부 노출 차단)
   - *(참고: 인터넷 환경에 따라 내 IP가 바뀌면 SSH/8080 타임아웃이 발생할 수 있으므로, 그때 이 규칙의 IP만 갱신하면 됩니다.)*
2. **EC2 → 인스턴스 → 인스턴스 시작** 클릭:
   - **이름**: `minilog-ec2`
   - **AMI(OS)**: `Ubuntu Server 24.04 LTS (HVM)` (프리티어 사용 가능 표시 확인)
   - **인스턴스 유형**: **`t3.micro`** (무료 대상 확인, 1GB RAM)
   - **키 페어(로그인)**: 새 키 페어 생성 → 이름 `minilog-key`, 유형 `RSA`, 형식 `.pem` → `~/.ssh/`에 보관(Git 저장소 안에는 절대 두지 않음)
   - **네트워크 설정**: 기존 보안 그룹 선택 → **`minilog-sg`**, 퍼블릭 IP 자동 할당 `사용`
   - **스토리지 구성**: `20 GiB` (`gp3`), **암호화 사용 체크**
   - **고급 세부 정보 → 메타데이터 버전**: **`V2 전용(토큰 필수)` (IMDSv2)** *(SSRF 공격으로 임시 자격 증명이 탈취되는 것을 막는 실무 필수 보안 설정)*
3. 요약 패널에서 프리티어 사용 가능 표시를 확인한 뒤 **인스턴스 시작** 클릭 → 상태가 `실행 중`이 되면 **퍼블릭 IPv4 주소**를 복사합니다.

### 2-2. SSH 접속 및 Swap 메모리 2GB 설정 (매우 중요!)
> `t2.micro`/`t3.micro`는 RAM이 1GB뿐이라, Docker 안에서 `./gradlew bootJar`를 돌리면 메모리 부족(OOM)으로 서버가 멈출 수 있습니다. **Swap 2GB**를 먼저 만들어 두면 안정적으로 빌드됩니다.

```bash
# 1. 로컬 PC에서 키 권한 설정 후 SSH 접속
chmod 400 ~/.ssh/minilog-key.pem
ssh -i ~/.ssh/minilog-key.pem ubuntu@<EC2-퍼블릭-IP>

# 2. EC2 내부에서 Swap 2GB 생성 및 활성화
sudo fallocate -l 2G /swapfile
sudo chmod 600 /swapfile
sudo mkswap /swapfile
sudo swapon /swapfile
echo '/swapfile none swap sw 0 0' | sudo tee -a /etc/fstab

# 3. Swap 적용 확인 (Swap: 2.0Gi 표시되면 성공)
free -h
```

### 2-3. EC2에 Docker & Docker Compose 설치
```bash
sudo apt-get update
sudo apt-get install -y ca-certificates curl git

# Docker 공식 설치 스크립트 사용
curl -fsSL https://get.docker.com | sudo sh

# ubuntu 계정이 sudo 없이 docker 명령을 쓰도록 그룹 추가
sudo usermod -aG docker ubuntu
newgrp docker

# 설치 확인
docker --version
docker compose version
```

### 2-4. 프로젝트 클론 및 `.env` 실제 값 설정
```bash
git clone https://github.com/hyobeom00/to-do-list.git
cd to-do-list/minilog-graphql-with-docker
cp .env.example .env
chmod 600 .env          # 소유자 본인만 읽고 쓸 수 있도록 권한 제한

# 256비트(32바이트) 안전한 무작위 JWT_SECRET 생성 (출력값을 복사해 .env에 넣기)
openssl rand -base64 32

# .env 편집 (DB_PASSWORD, MYSQL_ROOT_PASSWORD, JWT_SECRET을 실제 값으로 입력)
# 운영 모드 테스트 시 SPRING_PROFILES_ACTIVE=prod 로 설정!
nano .env
```

`.env` 작성 예시 (실제 비밀번호는 더 길고 복잡하게 설정):
```properties
DB_URL=jdbc:mysql://mysql:3306/minilog_db
DB_USERNAME=minilog_user
DB_PASSWORD=<강력한-DB-비밀번호>
MYSQL_ROOT_PASSWORD=<강력한-ROOT-비밀번호>
SPRING_PROFILES_ACTIVE=prod
CORS_ALLOWED_ORIGINS=http://localhost:3000
JWT_SECRET=<openssl rand -base64 32로 생성한 값>
```

### 2-5. Docker Compose로 빌드·실행 및 헬스체크 확인
```bash
# 백그라운드(-d)로 이미지 빌드(--build) 및 실행
docker compose up -d --build

# 컨테이너 실행 상태 확인 (mysql: healthy, app: Up)
docker compose ps

# 앱 기동 로그 확인 (Flyway V1 마이그레이션 성공 및 Started MinilogApplication 확인)
docker compose logs -f app
```

앱이 뜬 뒤 헬스체크와 회원가입/로그인을 검증합니다:
```bash
# 1. 헬스체크 확인 (응답: {"status":"UP"})
curl http://localhost:8080/actuator/health

# 2. 외부(내 PC)에서도 확인
curl http://<EC2-퍼블릭-IP>:8080/actuator/health

# 3. prod 프로파일 보안 확인 (Swagger UI는 401/404로 차단되어야 정상!)
curl -i http://<EC2-퍼블릭-IP>:8080/swagger-ui/index.html
```

### 2-6. 자주 겪는 에러 트러블슈팅 (방안 A)
- **빌드 도중 SSH가 먹통이 됨**: Swap 메모리 미설정(1GB RAM OOM) → EC2 재부팅 후 `2-2`의 Swap 2GB 먼저 적용.
- **브라우저에서 `:8080` 접속 타임아웃**: EC2 보안 그룹 인바운드에 `8080` 포트가 안 열려 있음.
- **`DB_PASSWORD must be set`**: `.env` 파일이 `minilog-graphql-with-docker/` 폴더 안에 없거나 값이 비어 있음.
- **코드 업데이트 후 재배포**:
  ```bash
  cd ~/to-do-list
  git pull origin main
  cd minilog-graphql-with-docker
  docker compose up -d --build
  ```

---

## 3. 방안 B 실습: ECR + RDS(MySQL) + App Runner + SSM (현업형 클라우드 아키텍처)

> 방안 A로 배포 흐름을 익혔다면, 이제 **앱과 DB를 분리**하고 **서버(EC2) 관리 없이** 배포하는 현업 표준 구조를 경험해 봅니다.

```text
[로컬 PC / GitHub Actions]
   │ docker push
   ▼
[Amazon ECR] (프라이빗 Docker 이미지 저장소)
   │ 자동 배포
   ▼
[AWS App Runner] ──(자동 HTTPS 도메인 + /actuator/health 헬스체크)
   │  ├─ 시크릿 읽기 ──▶ [AWS SSM Parameter Store (SecureString)]
   │  └─ VPC Connector ─▶ [Amazon RDS (MySQL 8.0, minilog_db)]
```

### 3-1. Amazon RDS (MySQL 8.4 LTS) 생성
1. **RDS → 데이터베이스 → 데이터베이스 생성**
2. **엔진**: `MySQL` **`8.4.x` (MySQL 8.4 LTS)**, **템플릿**: `프리티어` (`db.t3.micro` 또는 `db.t4g.micro`)
   - *(주의: MySQL 8.0은 2026년 7월 31일 RDS 표준 지원이 종료되어 유료 Extended Support가 필요하므로 반드시 **8.4 LTS**를 선택합니다. Spring Boot 3.5.16 및 Flyway와 100% 호환됩니다.)*
3. **자격 증명**: 마스터 사용자 이름(`minilog_user`), 강력한 마스터 비밀번호 설정.
4. **연결**: 퍼블릭 액세스 `아니요`(권장 — App Runner VPC Connector로 내부 연결), 기본 VPC 및 전용 보안 그룹(`minilog-rds-sg`, 인바운드 `3306`은 앱 보안 그룹에서만 허용).
5. **추가 구성 → 초기 데이터베이스 이름**: **`minilog_db`** (반드시 입력! 그래야 Flyway가 바로 `V1__init_minilog_schema.sql`을 실행합니다).
6. 생성 완료 후 **엔드포인트 주소**(`minilog-db.xxxx.ap-northeast-2.rds.amazonaws.com`) 복사.

### 3-2. Amazon ECR 리포지토리 생성 및 이미지 푸시
1. **ECR → 리포지토리 생성** → 이름: `minilog-graphql-with-docker` (프라이빗).
2. 로컬 PC(AWS CLI 설치·로그인 상태)에서 이미지 빌드 후 푸시:
   ```bash
   AWS_ACCOUNT_ID=$(aws sts get-caller-identity --query Account --output text)
   AWS_REGION=ap-northeast-2
   ECR_URI="${AWS_ACCOUNT_ID}.dkr.ecr.${AWS_REGION}.amazonaws.com/minilog-graphql-with-docker"

   # 1. ECR 로그인
   aws ecr get-login-password --region $AWS_REGION \
     | docker login --username AWS --password-stdin "${AWS_ACCOUNT_ID}.dkr.ecr.${AWS_REGION}.amazonaws.com"

   # 2. 이미지 빌드 & 태그 & 푸시
   cd /home/beom/eog-springboot3/minilog-graphql-with-docker
   docker build -t minilog-graphql-with-docker:latest .
   docker tag minilog-graphql-with-docker:latest "${ECR_URI}:latest"
   docker push "${ECR_URI}:latest"
   ```

### 3-3. AWS SSM Parameter Store에 시크릿 등록 (Standard 무료)
평문 환경 변수 대신 **SSM Parameter Store (`SecureString`)**에 민감 정보를 저장합니다.
1. **Systems Manager → Parameter Store → 파라미터 생성**:
   - `/minilog/prod/DB_PASSWORD` (유형: `SecureString`, 값: RDS 비밀번호)
   - `/minilog/prod/JWT_SECRET` (유형: `SecureString`, 값: `openssl rand -base64 32` 결과)
   - (OAuth2 사용 시) `/minilog/prod/GOOGLE_CLIENT_SECRET` 등 동일하게 등록

### 3-4. AWS App Runner 서비스 생성 및 배포
1. **App Runner → 서비스 생성**
2. **소스**: `컨테이너 레지스트리 → Amazon ECR` → 방금 푸시한 `minilog-graphql-with-docker:latest` 선택.
3. **서비스 설정**:
   - 포트: **`8080`**
   - 환경 변수 (일반):
     - `SPRING_PROFILES_ACTIVE` = `prod`
     - `DB_URL` = `jdbc:mysql://<RDS-엔드포인트>:3306/minilog_db`
     - `DB_USERNAME` = `minilog_user`
     - `CORS_ALLOWED_ORIGINS` = `https://<프론트엔드-도메인>`
   - 시크릿 참조 (SSM Parameter Store):
     - `DB_PASSWORD` → `/minilog/prod/DB_PASSWORD`
     - `JWT_SECRET` → `/minilog/prod/JWT_SECRET`
4. **상태 확인(Health check)**:
   - 프로토콜: `HTTP`, 경로: **`/actuator/health`** (우리가 `SecurityConfig`에서 `permitAll()`로 열어둔 경로!)
5. **네트워킹**:
   - 아웃바운드 트래픽: `사용자 지정 VPC` → **VPC 커넥터** 생성(RDS와 같은 VPC/서브넷 + RDS 보안 그룹에서 3306을 허용할 보안 그룹 선택).
6. **생성 및 배포** 클릭 → 수 분 후 자동 발급된 **HTTPS 도메인**(`https://xxxx.ap-northeast-2.awsapprunner.com`)으로 `/actuator/health` 접속 시 `{"status":"UP"}` 확인!

### 3-5. 운영 DB에서 최초 `ROLE_ADMIN` 계정 부여 방법
우리는 보안상 `username == "admin"` 하드코딩 자동 권한 상승을 제거했습니다. 따라서 운영 환경에서 관리자 계정을 만들 때는:
1. 일반 회원가입 API(`POST /api/v2/user`)로 관리자 계정을 먼저 가입시킵니다.
2. DB에 접속해 해당 사용자의 `id`를 확인한 뒤 `user_roles`에 `ROLE_ADMIN`을 수동 추가합니다:
   ```sql
   SELECT id, username FROM users WHERE username = 'my-admin';
   INSERT INTO user_roles (user_id, role) VALUES (<확인한-id>, 'ROLE_ADMIN');
   ```

### 3-6. OAuth2 소셜 로그인 운영 리다이렉트 URI 등록
운영 HTTPS 도메인이 생기면 Google Cloud Console / Kakao Developers / Naver Developers에 아래 콜백 URI를 등록합니다 (`server.forward-headers-strategy=framework` 덕분에 `{baseUrl}`이 자동으로 `https://`로 생성됩니다):
- `https://<운영-도메인>/login/oauth2/code/google`
- `https://<운영-도메인>/login/oauth2/code/kakao`
- `https://<운영-도메인>/login/oauth2/code/naver`

---

## 4. 실습 종료 후 과금 방지 리소스 정리 체크리스트

실습을 마친 뒤 사용하지 않을 리소스는 반드시 아래 순서대로 삭제하세요:
- [ ] **방안 A**: EC2 인스턴스 **종료(Terminate)** (중지가 아니라 종료해야 EBS 스토리지 요금도 멈춤) + 할당한 탄력적 IP(Elastic IP)가 있다면 **릴리스(Release)**
- [ ] **방안 B**:
  - [ ] App Runner 서비스 삭제 + VPC 커넥터 삭제
  - [ ] RDS 데이터베이스 삭제 (**"최종 스냅샷 생성" 체크 해제**, "자동 백업 보존" 체크 해제)
  - [ ] ECR 리포지토리(이미지) 삭제
  - [ ] (선택) SSM Parameter Store 파라미터 삭제

---

## 5. 스스로 점검해 보기
1. `t2.micro`/`t3.micro` EC2에서 Docker 빌드를 하기 전에 Swap 메모리를 설정하는 이유는 무엇인가요?
2. `application-prod.properties`에 `server.forward-headers-strategy=framework`가 없으면 AWS ALB/App Runner 뒤에서 어떤 문제가 생기나요?
3. 방안 A(EC2 + Docker Compose)와 방안 B(ECR + RDS + App Runner)의 가장 큰 운영상 차이는 무엇인가요?

> **다음 편 보기**: 실제 AWS EC2(방안 A) 배포 과정에서 겪은 12가지 실전 오류와 해결 과정은 [8편. AWS EC2 실전 배포 트러블슈팅 완전 정복](08-ec2-deployment-troubleshooting.md)에 정리되어 있습니다.
