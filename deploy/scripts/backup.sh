#!/usr/bin/env bash
# dev DB를 덤프해 백업 전용 S3 버킷에 올린다. 매일 04:00(KST)에 cron이 실행한다 (deploy/backup/setup.sh가 등록)
# 직접 실행: bash /home/ubuntu/app/scripts/backup.sh
# 복원 방법과 AWS 설정은 deploy/backup/README.md
#
# 서버 역할에는 올리기(s3:PutObject) 권한만 있어 S3에서 다시 확인할 수 없다. 그래서 올리기 전에 파일을 검사한다
# 보관 기간이 지난 파일은 버킷의 수명 주기 규칙이 지운다
set -euo pipefail
umask 077 # 덤프에는 개인정보가 있으므로 실행한 계정만 읽을 수 있게 한다

APP_DIR=/home/ubuntu/app
CONFIG_ENV=/home/ubuntu/config/.env
LOCK_FILE=/home/ubuntu/config/.backup.lock
export AWS_REGION="${AWS_REGION:-ap-northeast-2}"
MIN_BYTES=1024 # 빈 입력도 gzip하면 약 20바이트 파일이 된다

BACKUP_DISCORD_WEBHOOK_URL=""
WORK_DIR=""
STEP="준비"

# .env는 Docker Compose 형식이라 셸로 실행(source)하지 않고 필요한 값만 읽는다
read_env() {
  sed -n "s/^$1=//p" "$CONFIG_ENV" | tail -n 1 | sed -E "s/^[[:space:]]+//; s/[[:space:]]+$//; s/^\"(.*)\"$/\1/; s/^'(.*)'$/\1/"
}

# 알림이 실패해도 백업 결과는 바뀌지 않는다. 웹훅 주소는 프로세스 목록에 보이지 않게 표준 입력으로 넘긴다
notify() {
  if [[ -z "$BACKUP_DISCORD_WEBHOOK_URL" ]]; then
    echo "BACKUP_DISCORD_WEBHOOK_URL이 없어 알림을 건너뜁니다." >&2
    return 0
  fi
  printf 'url = "%s"\n' "$BACKUP_DISCORD_WEBHOOK_URL" |
    curl --config - --silent --show-error --fail --max-time 10 --retry 2 --output /dev/null \
      --header 'Content-Type: application/json' --data "{\"content\": \"$1\"}" ||
    echo "Discord 알림을 보내지 못했습니다." >&2
}

# 어디에서 멈춰도 임시 파일을 지우고, 실패면 알린다
finish() {
  local code=$?
  trap - EXIT
  set +e
  if [[ -n "$WORK_DIR" ]]; then
    rm -rf "$WORK_DIR"
  fi
  if ((code != 0)); then
    echo "백업 실패: $STEP (종료 코드 $code)" >&2
    notify "❌ dev DB 백업 실패: $STEP 단계. 서버에서 journalctl -t highfive-backup 으로 확인해 주세요."
  fi
  exit "$code"
}
trap finish EXIT
trap 'exit 129' HUP
trap 'exit 130' INT
trap 'exit 143' TERM

BACKUP_DISCORD_WEBHOOK_URL="$(read_env BACKUP_DISCORD_WEBHOOK_URL)"

STEP="중복 실행 확인"
exec 9> "$LOCK_FILE"
if ! flock -n 9; then
  echo "다른 백업이 아직 실행 중입니다." >&2
  exit 1
fi

STEP="설정 확인"
BACKUP_BUCKET="$(read_env BACKUP_BUCKET)"
if [[ -z "$BACKUP_BUCKET" ]]; then
  echo "$CONFIG_ENV 에 BACKUP_BUCKET이 없습니다." >&2
  exit 1
fi
cd "$APP_DIR"
WORK_DIR="$(mktemp -d)"
FILENAME="highfive-dev-$(TZ=Asia/Seoul date +%Y%m%d-%H%M).sql.gz"
FILE="$WORK_DIR/$FILENAME"

STEP="덤프"
# 비밀번호는 컨테이너가 이미 가진 환경변수를 컨테이너 안에서만 쓴다. 압축 전 파일은 디스크에 남기지 않는다
# shellcheck disable=SC2016
timeout 30m docker compose --env-file "$CONFIG_ENV" --env-file ./image.env exec -T mysql sh -c \
  'MYSQL_PWD="$MYSQL_ROOT_PASSWORD" exec mysqldump -uroot --single-transaction --quick \
    --routines --triggers --default-character-set=utf8mb4 --hex-blob --set-gtid-purged=OFF \
    highfive' < /dev/null | gzip -c > "$FILE"

STEP="파일 검사"
gzip -t "$FILE"
size=$(stat -c %s "$FILE")
if ((size < MIN_BYTES)); then
  echo "백업 파일이 너무 작습니다: ${size}바이트" >&2
  exit 1
fi
# mysqldump는 끝까지 마쳤을 때만 마지막 줄에 이 문구를 쓴다
zcat "$FILE" | tail -n 5 | grep "Dump completed" > /dev/null
# 다른 DB나 빈 DB를 백업하지 않았는지 확인한다
# shellcheck disable=SC2016
zcat "$FILE" | grep 'CREATE TABLE `flyway_schema_history`' > /dev/null

STEP="S3 업로드"
timeout 30m aws s3 cp "$FILE" "s3://$BACKUP_BUCKET/dev/$FILENAME" \
  --checksum-algorithm SHA256 --no-progress

STEP="완료"
readable_size="$(numfmt --to=iec --suffix=B "$size")"
echo "백업 성공: $FILENAME ($readable_size)"
# 매일 오는 이 알림이 끊기면 cron이나 서버가 멈춘 것이다
notify "✅ dev DB 백업 성공: $FILENAME ($readable_size)"
