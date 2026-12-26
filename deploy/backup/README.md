# dev DB 백업과 복원

매일 04:00(KST)에 서버의 cron이 `scripts/backup.sh`를 실행해 DB를 S3 백업 버킷의 `dev/`에 올린다.
백업본은 5일 안에 자동으로 지워진다. 개인정보가 들어 있으므로 복구 목적으로만 쓴다.

운영(prod) DB는 이 방식을 쓰지 않는다.

## 1. 처음 설정

### AWS 콘솔

1. S3 백업 전용 버킷을 만든다 (서울 리전, 이미지·배포 버킷과 분리)
   - 퍼블릭 액세스 모두 차단, ACL 비활성, 버전 관리 끔, 기본 암호화 SSE-S3
2. 버킷 **수명 주기 규칙**을 만든다 (버킷 전체에 적용)
   - 현재 버전 객체 만료: **4일**. S3가 만료 시각을 다음 UTC 자정으로 올리므로 4일이어야 5일을 넘지 않는다
   - 완료되지 않은 멀티파트 업로드 삭제: 1일
3. 버킷 정책에 HTTPS만 허용하는 규칙을 넣는다

   ```json
   {
     "Version": "2012-10-17",
     "Statement": [
       {
         "Sid": "DenyInsecureTransport",
         "Effect": "Deny",
         "Principal": "*",
         "Action": "s3:*",
         "Resource": ["arn:aws:s3:::<백업 버킷>", "arn:aws:s3:::<백업 버킷>/*"],
         "Condition": { "Bool": { "aws:SecureTransport": "false" } }
       }
     ]
   }
   ```

4. EC2 역할에 올리기 권한만 추가한다. 조회·삭제 권한은 주지 않는다

   ```json
   {
     "Version": "2012-10-17",
     "Statement": [
       {
         "Effect": "Allow",
         "Action": "s3:PutObject",
         "Resource": "arn:aws:s3:::<백업 버킷>/dev/*"
       }
     ]
   }
   ```

5. 서버 `.env`의 `ACCOUNT_ENCRYPTION_KEY`, `APPLE_TOKEN_ENCRYPTION_KEY`, `JWT_SECRET`을
   SSM Parameter Store에 `SecureString`으로 따로 보관한다. **백업 버킷에는 두지 않는다**
   - 앞의 두 키가 없으면 DB를 복원해도 계좌번호와 애플 토큰을 풀 수 없다

### 서버

1. `/home/ubuntu/config/.env`에 `BACKUP_BUCKET`, `BACKUP_DISCORD_WEBHOOK_URL`을 넣는다
2. 한 번 직접 실행해 S3에 파일이 생기고 Discord 알림이 오는지 본다

   ```bash
   bash /home/ubuntu/app/scripts/backup.sh
   ```

3. cron을 등록한다

   ```bash
   sudo bash /home/ubuntu/app/backup/setup.sh
   ```

## 2. 확인

- 매일 Discord에 성공 알림이 온다. **알림이 오지 않으면** cron이나 서버가 멈춘 것이다
- 실행 기록: `journalctl -t highfive-backup --since "2 days ago"`
- 이 스크립트가 없는 예전 버전으로 배포를 되돌리면 백업도 멈춘다. 되돌린 기간에는 성공 알림을 확인한다

## 3. 백업본이 복원되는지 시험

서버는 메모리가 작으므로 Docker가 있는 PC에서 한다. Windows는 Git Bash를 쓴다 (PowerShell은 파일을 깨뜨릴 수 있다).
S3 콘솔에서 백업 파일을 내려받은 폴더에서 실행한다.

```bash
FILE=highfive-dev-YYYYMMDD-HHMM.sql.gz

docker run -d --name highfive-restore-test -e MYSQL_ROOT_PASSWORD=restore-test \
  -e MYSQL_DATABASE=highfive mysql:8.4 \
  --character-set-server=utf8mb4 --collation-server=utf8mb4_unicode_ci
until docker exec highfive-restore-test mysqladmin ping -h 127.0.0.1 --silent; do sleep 2; done

gunzip -c "$FILE" | docker exec -i -e MYSQL_PWD=restore-test highfive-restore-test \
  mysql -uroot --default-character-set=utf8mb4 highfive

# 마지막 마이그레이션 번호와 주요 테이블 행 수
docker exec -i -e MYSQL_PWD=restore-test highfive-restore-test mysql -uroot -t highfive <<'SQL'
SELECT version, description, success FROM flyway_schema_history
  ORDER BY installed_rank DESC LIMIT 1;
SELECT (SELECT COUNT(*) FROM users) AS users, (SELECT COUNT(*) FROM bands) AS bands,
  (SELECT COUNT(*) FROM concerts) AS concerts, (SELECT COUNT(*) FROM bookings) AS bookings;
SQL

# 끝나면 개인정보가 남지 않게 지운다
docker rm -fv highfive-restore-test
rm "$FILE"
```

## 4. dev 서버에 복원

지금 DB를 지우고 백업 시점으로 되돌린다. **백업 이후의 데이터는 사라진다.**

1. 백업 파일을 서버의 `/home/ubuntu/restore.sql.gz`로 옮긴다 (서버 역할에는 S3 조회 권한이 없다)
2. 서버를 새로 만든 경우 `.env`의 암호화 키를 SSM Parameter Store에 보관한 값으로 채운다
3. 앱을 멈추고 DB를 새로 만든 뒤 복원한다. 괄호까지 **한 번에** 붙여넣는다.
   중간에 실패하면 거기서 멈추고, 파일 검사에서 멈췄다면 DB는 그대로다

   ```bash
   (
   set -euo pipefail
   cd /home/ubuntu/app
   compose() { docker compose --env-file /home/ubuntu/config/.env --env-file ./image.env "$@"; }

   # 파일이 깨졌거나 덤프가 중간에 끊겼으면 여기서 멈춘다
   gzip -t /home/ubuntu/restore.sql.gz
   zcat /home/ubuntu/restore.sql.gz | tail -n 5 | grep "Dump completed"
   compose stop app

   # 백업 이후에 생긴 테이블이 남으면 앱이 시작할 때 마이그레이션이 실패하므로 DB를 비우고 넣는다
   compose exec -T mysql sh -c 'MYSQL_PWD="$MYSQL_ROOT_PASSWORD" mysql -uroot -e "DROP DATABASE highfive; CREATE DATABASE highfive"'
   gunzip -c /home/ubuntu/restore.sql.gz | compose exec -T mysql sh -c \
     'MYSQL_PWD="$MYSQL_ROOT_PASSWORD" mysql -uroot --default-character-set=utf8mb4 highfive'

   compose start app
   bash scripts/health.sh
   rm /home/ubuntu/restore.sql.gz
   echo "복원 완료"
   )
   ```

   "복원 완료"가 나오지 않으면 실패한 것이다. 백업 파일은 남아 있으므로 원인을 고치고 다시 실행한다.
   DB를 비운 뒤에 실패했다면 앱은 멈춰 있다

4. 다음 날 03:30(KST)에 관객 개인정보 파기가 다시 도는지 확인한다

백업 이후 탈퇴한 회원은 복원하면 되살아난다. 자동으로 다시 지우는 기능은 없다.
