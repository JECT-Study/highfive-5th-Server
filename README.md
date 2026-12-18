# highfive-5th-Server

아마추어 밴드들이 합동 공연을 함께 준비하는 앱 highfive의 백엔드입니다.

- Java 17, Spring Boot 4.1.2, Gradle
- MySQL 8.4, Redis 7

## 로컬 실행

### 1. `.env` 만들기

DB 계정과 JWT 키는 레포에 없습니다. `.env.example`을 `.env`로 복사하고 `[필수]` 값을 채웁니다. 비어 있으면 `docker compose`와 서버가 시작하지 않습니다.

```
DB_USERNAME=아무_계정
DB_PASSWORD=아무_비밀번호
MYSQL_ROOT_PASSWORD=아무_비밀번호   # Docker를 쓸 때만
JWT_SECRET=                         # openssl rand -base64 32 결과
```

### 2. MySQL·Redis 준비

**Docker를 쓰는 경우**

```bash
docker compose up -d
```

`compose.yaml`이 MySQL과 Redis를 띄웁니다. 처음 실행할 때 DB(`highfive`)와 `.env`에 적은 계정이 만들어집니다.

이미 Docker MySQL을 띄운 적이 있다면 계정은 그때 만들어진 값 그대로입니다. 예전 기본값(`highfive` / `highfive`)을 쓰던 경우 `.env`에 같은 값을 넣거나, `docker compose down -v`로 데이터를 지우고 다시 만듭니다.

끌 때는 `docker compose down`을 실행합니다. 데이터는 볼륨에 남습니다.

**MySQL을 직접 설치한 경우**

MySQL 8.4, Redis 7로 버전을 맞추고, DB를 먼저 만듭니다.

```sql
CREATE DATABASE highfive CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;
```

`.env`에는 자기 계정과 포트를 적습니다.

```
DB_PORT=3306
DB_USERNAME=root
DB_PASSWORD=내_비밀번호
```

### 3. 서버 실행

```bash
./gradlew bootRun
```

프로필을 지정하지 않으면 `local`로 실행됩니다. `local` 프로필은 루트의 `.env`에서 DB 계정과 JWT 키를 읽습니다.

### 포트가 겹칠 때

이미 3306이나 6379를 쓰고 있다면 `.env`에서 `DB_PORT`, `REDIS_PORT`를 바꿉니다. `compose.yaml`과 Spring이 같은 값을 읽습니다.

## 설정 파일

| 파일 | 용도 |
| --- | --- |
| `application.yml` | 공통 설정. 접속 정보는 환경변수로 받는다 |
| `application-local.yml` | 로컬 개발용 (기본 프로필) |
| `src/test/resources/application.yml` | 테스트용. 기본은 H2 인메모리 DB, MySQL 전용 쿼리를 검사하는 리포지토리 테스트는 Testcontainers로 MySQL을 띄운다 |

비밀값은 레포에 커밋하지 않습니다. 로컬 값은 `.env`에 두고, 새 변수를 추가하면 `.env.example`에도 이름을 적어 주세요.

테스트에 Testcontainers가 포함돼 있어서 `./gradlew check`를 돌릴 때는 Docker가 켜져 있어야 합니다.

## 배포 (dev 서버)

dev 서버(EC2)는 GitHub Actions → ECR → CodeDeploy로 배포합니다. `develop`에 push되면 CI(`./gradlew check`)가 먼저 돌고, **CI가 성공한 뒤에만** `.github/workflows/deploy-dev.yml`이 이미지를 빌드해 ECR에 올리고(태그는 커밋 SHA) CodeDeploy로 배포합니다. CI가 실패하면 배포하지 않습니다. 배포 시작 시점에 `develop` 맨 끝이 아닌 커밋은 건너뜁니다. 레포 변수 `AWS_ROLE_ARN`이 없으면 배포를 건너뜁니다. 수동 실행은 Actions 탭의 `Deploy dev`에서 하며, 이 경로는 CI를 거치지 않습니다.

| 파일 | 용도 |
| --- | --- |
| `Dockerfile` | 배포 이미지. `docker build -t highfive-api .`로 로컬에서도 빌드할 수 있다 |
| `deploy/compose.yaml` | dev 서버에서 앱·MySQL·Redis를 띄운다 |
| `deploy/appspec.yml`, `deploy/scripts/` | CodeDeploy가 실행하는 배포·헬스 체크 스크립트 |
| `.github/workflows/deploy-dev.yml` | develop CI 성공 후 빌드·ECR push·CodeDeploy 배포. 레포 변수 `AWS_ROLE_ARN`, `ECR_REPOSITORY`, `DEPLOY_BUCKET` 필요 |
| `deploy/.env.example` | dev 서버의 `/home/ubuntu/config/.env`에 둘 변수 목록 |
| `deploy/nginx/` | 서버에 직접 설치하는 Nginx 설정(`highfive.conf`)과 적용 스크립트(`setup.sh`) |

헬스 체크는 `/actuator/health`를 씁니다. 이 경로는 서버 안에서만 쓰고, Nginx가 밖에서는 막습니다.

### 배포 실패와 이전 버전 되돌리기

**배포가 실패한 경우:** 새 버전이 헬스 체크를 통과하지 못하면 CodeDeploy가 마지막으로 성공한 버전을 다시 배포합니다. 배포 그룹 `dev`의 "배포 실패 시 롤백" 설정이 켜져 있어야 합니다. 복구 결과는 Discord 실패 알림의 "서버 상태"에 나옵니다. 배포 묶음은 S3에 30일만 보관하므로, 마지막 성공 배포가 그보다 오래됐으면 자동 복구가 되지 않습니다. 이때는 아래 방법으로 직접 배포합니다.

**배포는 성공했지만 기능에 문제가 있는 경우:** 원하는 버전을 직접 배포합니다.

1. Actions 탭 → `Deploy dev` → `Run workflow`에서 브랜치는 `develop`으로 둡니다.
2. 되돌릴 커밋 SHA를 넣고 실행합니다. 전에 배포에 성공한 머지 커밋을 고릅니다. `develop`에 없는 커밋은 거부됩니다.
3. 문제가 된 변경은 revert하거나 고칩니다. 그대로 두면 다음 머지 때 최신 `develop`과 함께 다시 배포됩니다.

**DB 변경은 되돌아가지 않습니다.**

- 컬럼 삭제·이름 변경은 두 번에 나눠 배포합니다. 먼저 코드에서 쓰지 않게 하고, 다음 배포에서 마이그레이션으로 지웁니다. 한 번에 하면 이전 버전이 뜨지 않습니다.
- 기본값 없는 `NOT NULL` 컬럼 추가, 컬럼 타입·`ENUM` 값 축소도 조심합니다. 이전 버전이 뜨더라도 저장할 때 오류가 날 수 있습니다.
- 마이그레이션이 중간에 실패하면 이전 버전도 뜨지 않을 수 있습니다. DB 상태를 확인하고 직접 고쳐야 합니다.

### Nginx · HTTPS (dev 서버)

Nginx는 컨테이너가 아니라 서버에 직접 설치하고, 80번으로 받아 앱(`127.0.0.1:8080`)으로 넘깁니다. 배포(CodeDeploy)는 앱 컨테이너만 다시 만들기 때문에 Nginx는 배포와 따로 유지됩니다. 설정은 서버에서 한 번 적용합니다. 배포가 `/home/ubuntu/app`에 파일을 풀어 두므로 거기서 실행합니다.

```bash
# HTTP만 (http://<서버 IP>로 접속)
sudo bash /home/ubuntu/app/nginx/setup.sh

# 도메인 연결 + HTTPS (DNS에 도메인 → 서버 IP A 레코드가 먼저 있어야 함)
sudo CERTBOT_EMAIL=이메일 bash /home/ubuntu/app/nginx/setup.sh dev-api.example.com
```

같은 명령을 다시 실행해도 됩니다. 설정 파일을 고쳤다면 배포가 끝난 뒤 다시 실행해 적용합니다. 인증서 갱신은 certbot 타이머가 자동으로 합니다.

## PR 전에

```bash
./gradlew spotlessApply   # 포맷 자동 정렬 (Google Java Style)
./gradlew check           # 포맷 검사 + Checkstyle + 테스트
```

`./gradlew check`가 통과해야 PR을 올릴 수 있습니다. PR을 올리면 GitHub Actions(`.github/workflows/ci.yml`)가 같은 검사를 다시 돌립니다. 실패하면 Actions 탭의 `reports` 아티팩트에서 Checkstyle·테스트 리포트를 볼 수 있습니다.

## Discord 알림

PR마다 알리지 않고, 머지된 뒤 **dev 배포 결과**만 Discord 채널로 보냅니다. 머지된 PR 제목·작성자, 커밋, 소요 시간이 들어가고, PR 제목에 `JECT-123`이 있으면 Jira 링크도 붙습니다.

- dev 배포 성공 · 실패 (`deploy-dev.yml`의 `notify` 잡). 실패하면 실패한 단계와 서버 상태(기존 버전 유지, 자동 복구 여부)가 함께 나옵니다. 더 새 커밋이 있어 건너뛴 배포와 취소된 배포는 알리지 않습니다
- `develop`의 CI가 실패했을 때 (`discord-notify.yml`). CI가 실패하면 배포가 시작되지 않아서 이 알림이 유일한 신호입니다
- 수동으로 배포를 실행했을 때도 결과를 알리고, 제목에 "수동 실행"이 붙습니다

webhook URL은 레포 Settings → Secrets and variables → Actions의 `DISCORD_WEBHOOK_URL`에 둡니다. 등록하지 않으면 알림만 건너뛰고 워크플로는 성공합니다.
