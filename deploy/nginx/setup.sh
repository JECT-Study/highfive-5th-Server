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
systemctl reload nginx || systemctl restart nginx

if [[ -n "$DOMAIN" ]]; then
  # --redirect: HTTP 요청을 HTTPS로 넘기게 설정. 갱신은 certbot 타이머가 알아서 한다
  certbot --nginx -d "$DOMAIN" --non-interactive --agree-tos \
    -m "$CERTBOT_EMAIL" --redirect
  systemctl list-timers certbot.timer --no-pager || true
fi

echo "Nginx 적용 완료"
if [[ -n "$DOMAIN" ]]; then
  echo "확인: curl -sI https://$DOMAIN/api/v1/ (502만 아니면 앱까지 연결된 것)"
else
  echo "확인: curl -sI http://127.0.0.1/api/v1/ (502만 아니면 앱까지 연결된 것)"
fi
