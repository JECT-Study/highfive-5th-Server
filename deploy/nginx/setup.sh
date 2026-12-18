#!/usr/bin/env bash
# dev 서버(EC2)에 Nginx를 설치하고 설정을 적용한다. 서버에서 직접 실행한다 (배포 훅에는 넣지 않음)
#
#   sudo bash /home/ubuntu/app/nginx/setup.sh                  # HTTP만: http://<탄력적 IP>로 접속
#   sudo CERTBOT_EMAIL=me@example.com \
#     bash /home/ubuntu/app/nginx/setup.sh dev-api.example.com   # 도메인 연결 + HTTPS
#
# 같은 명령을 다시 실행해도 된다 (설정 파일을 다시 복사하고, 인증서는 있으면 재사용한다)
# 도메인을 넣으려면 DNS에 도메인 → 서버 IP A 레코드가 먼저 걸려 있어야 한다
# 설정 파일을 레포에서 고쳤다면 새 배포가 끝난 뒤 이 스크립트를 다시 실행해 적용한다
# (HTTPS를 쓰는 서버는 도메인까지 넣어 실행해야 certbot이 443 설정을 다시 넣는다)
# 접속 기록 형식(highfive.conf)과 보관 기간(logrotate)도 이 스크립트가 적용한다
set -euo pipefail

DOMAIN="${1:-}"
SRC_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
CONF_DEST=/etc/nginx/conf.d/highfive.conf

if [[ $EUID -ne 0 ]]; then
  echo "sudo로 실행해 주세요." >&2
  exit 1
fi

if [[ -n "$DOMAIN" && -z "${CERTBOT_EMAIL:-}" ]]; then
  echo "도메인을 넣으면 CERTBOT_EMAIL(인증서 만료 알림을 받을 이메일) 환경변수가 필요합니다." >&2
  exit 1
fi

export DEBIAN_FRONTEND=noninteractive
apt-get update -y
apt-get install -y nginx
if [[ -n "$DOMAIN" ]]; then
  apt-get install -y certbot python3-certbot-nginx
fi

# 기본 사이트가 80번 default_server를 잡고 있어서 충돌하므로 끈다
rm -f /etc/nginx/sites-enabled/default

# 레포 설정 파일을 덮어쓰면 certbot이 넣어 둔 443(HTTPS) 설정이 빠진다.
# 도메인 없이 실행하면 그대로 HTTPS가 꺼지므로 막는다
if [[ -z "$DOMAIN" && -f "$CONF_DEST" ]] && grep -q "listen 443" "$CONF_DEST"; then
  echo "지금 설정에 HTTPS(443)가 있습니다. 도메인과 CERTBOT_EMAIL을 넣어 실행해 주세요." >&2
  exit 1
fi

# 인증서가 이미 있으면(HTTPS 운영 중) certbot이 실패했을 때 되돌릴 수 있게 지금 설정을 보관한다
HAS_CERT=false
if [[ -n "$DOMAIN" && -d "/etc/letsencrypt/live/$DOMAIN" ]]; then
  HAS_CERT=true
fi
BACKUP_DIR="$(mktemp -d)"
if [[ -f "$CONF_DEST" ]]; then
  cp -p "$CONF_DEST" "$BACKUP_DIR/highfive.conf"
fi
cp -p /etc/nginx/nginx.conf "$BACKUP_DIR/nginx.conf"

restore_nginx() {
  echo "certbot이 실패해 이전 Nginx 설정(HTTPS 포함)으로 되돌립니다." >&2
  if [[ -f "$BACKUP_DIR/highfive.conf" ]]; then
    cp -p "$BACKUP_DIR/highfive.conf" "$CONF_DEST"
  fi
  cp -p "$BACKUP_DIR/nginx.conf" /etc/nginx/nginx.conf
  nginx -t && systemctl reload nginx
}

install -m 644 "$SRC_DIR/highfive.conf" "$CONF_DEST"
if [[ -n "$DOMAIN" ]]; then
  sed -i "s/server_name _;/server_name $DOMAIN;/" "$CONF_DEST"
fi

# 접속 기록은 highfive.conf가 정한 형식으로만 남긴다.
# nginx.conf의 기본 access_log 줄이 남아 있으면 쿼리까지 담긴 기본 형식으로도 함께 쌓이므로 지운다
sed -i -E 's|^([[:space:]]*)access_log[[:space:]]+/var/log/nginx/access\.log;|\1# access_log: conf.d/highfive.conf에서 정한다|' \
  /etc/nginx/nginx.conf

# 기록 보관 기간(접속 기록 3개월). Ubuntu 기본 설정(14일)을 바꾼다
install -m 644 "$SRC_DIR/logrotate" /etc/logrotate.d/nginx
logrotate --debug /etc/logrotate.d/nginx > /dev/null

nginx -t
systemctl enable nginx
if [[ "$HAS_CERT" == true ]] && systemctl is-active --quiet nginx; then
  # 지금 불러오면 certbot이 443을 다시 넣기 전까지 HTTPS가 끊긴다. certbot 뒤에 불러온다
  :
else
  systemctl reload nginx || systemctl restart nginx
fi

if [[ -n "$DOMAIN" ]]; then
  # 인증서 자동 갱신(certbot 타이머)과 겹치면 "Another instance of Certbot" 오류가 나므로 끝날 때까지 기다린다
  for _ in $(seq 1 60); do
    pgrep -x certbot > /dev/null || break
    echo "다른 certbot이 실행 중이라 5초 기다립니다..."
    sleep 5
  done

  # --redirect: HTTP 요청을 HTTPS로 넘기게 설정. 갱신은 certbot 타이머가 알아서 한다
  # --keep-until-expiring: 인증서가 있으면 새로 받지 않고 그대로 다시 넣는다
  if ! certbot --nginx -d "$DOMAIN" --non-interactive --agree-tos \
    -m "$CERTBOT_EMAIL" --redirect --keep-until-expiring; then
    if [[ "$HAS_CERT" == true ]]; then
      restore_nginx
    fi
    echo "certbot 실패. 잠시 뒤 같은 명령으로 다시 실행해 주세요." >&2
    exit 1
  fi
  nginx -t
  systemctl reload nginx
  systemctl list-timers certbot.timer --no-pager || true
fi
rm -rf "$BACKUP_DIR"

echo "Nginx 적용 완료"
if [[ -n "$DOMAIN" ]]; then
  echo "확인: curl -sI https://$DOMAIN/api/v1/ (502만 아니면 앱까지 연결된 것)"
else
  echo "확인: curl -sI http://127.0.0.1/api/v1/ (502만 아니면 앱까지 연결된 것)"
fi
