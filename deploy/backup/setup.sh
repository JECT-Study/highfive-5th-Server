#!/usr/bin/env bash
# dev 서버(EC2)에 매일 04:00(KST) DB 백업 cron을 등록한다. 서버에서 한 번 직접 실행한다 (배포 훅에는 넣지 않음)
#
#   sudo bash /home/ubuntu/app/backup/setup.sh
#
# 같은 명령을 다시 실행해도 된다. 먼저 README.md의 AWS 설정과 서버 .env를 끝낸다
# 03:30(KST)에 도는 관객 개인정보 파기 다음에 백업한다
set -euo pipefail

CONFIG_ENV=/home/ubuntu/config/.env
CRON_FILE=/etc/cron.d/highfive-backup

if [[ $EUID -ne 0 ]]; then
  echo "sudo로 실행해 주세요." >&2
  exit 1
fi

if [[ ! -r "$CONFIG_ENV" ]]; then
  echo "$CONFIG_ENV 파일이 없습니다." >&2
  exit 1
fi

# 공백이나 빈 따옴표만 있는 값도 비어 있는 것으로 본다
for name in BACKUP_BUCKET BACKUP_DISCORD_WEBHOOK_URL; do
  value="$(sed -n "s/^$name=//p" "$CONFIG_ENV" | tail -n 1 | tr -d "\"'[:space:]")"
  if [[ -z "$value" ]]; then
    echo "$CONFIG_ENV 에 $name 값을 먼저 넣어 주세요." >&2
    exit 1
  fi
done

# Ubuntu 기본 cron은 CRON_TZ를 따르지 않고 서버 시간대로 실행하므로, 시간대에 맞는 시각을 적는다
timezone="$(timedatectl show --property=Timezone --value)"
case "$timezone" in
  UTC | Etc/UTC) hour=19 ;;
  Asia/Seoul) hour=4 ;;
  *)
    echo "서버 시간대가 UTC나 Asia/Seoul이 아닙니다: $timezone" >&2
    exit 1
    ;;
esac

# 출력은 시스템 로그에 남긴다 (보관·정리는 journald가 한다)
cat > "$CRON_FILE" <<EOF
# dev DB 백업, 매일 04:00 KST (서버 시간대 $timezone). deploy/backup/setup.sh가 만든 파일
SHELL=/bin/bash
PATH=/usr/local/sbin:/usr/local/bin:/usr/sbin:/usr/bin:/sbin:/bin
0 $hour * * * ubuntu bash /home/ubuntu/app/scripts/backup.sh 2>&1 | logger -t highfive-backup
EOF
chmod 644 "$CRON_FILE"
systemctl enable --now cron

echo "등록 완료: 매일 04:00 KST (서버 시간대 $timezone)"
echo "지금 한 번 실행: sudo -u ubuntu bash /home/ubuntu/app/scripts/backup.sh"
echo "실행 기록 보기: journalctl -t highfive-backup"
