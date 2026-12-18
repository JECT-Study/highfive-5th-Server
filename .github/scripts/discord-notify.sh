#!/usr/bin/env bash
# GitHub 이벤트를 Discord 임베드 메시지로 보낸다 (discord-notify.yml, deploy-dev.yml에서 호출)
# 입력은 모두 환경변수로 받는다. DRY_RUN=1이면 보내지 않고 JSON만 출력한다
#
#   KIND=deploy_success | deploy_failed : COMMIT_SHA, COMMIT_MESSAGE, PRS_TSV, ACTOR, RUN_URL,
#                                         DURATION, TRIGGER, FAILED_STEP·SERVER_STATE(실패일 때)
#     PRS_TSV: 배포된 커밋에 연결된 PR을 한 줄에 하나씩 "번호<TAB>제목<TAB>작성자"로 (없으면 빈 값)
#   KIND=ci_failed                      : BRANCH, COMMIT_MESSAGE, ACTOR, RUN_URL
set -euo pipefail

JIRA_BROWSE_URL="https://ject04.atlassian.net/browse"

# 제목에서 첫 번째 JECT-123을 찾아 Jira 링크로 만든다. 없으면 "-"
jira_link() {
  local key
  key=$(grep -oE 'JECT-[0-9]+' <<<"$1" | head -n 1 || true)
  if [[ -n "$key" ]]; then
    echo "[$key]($JIRA_BROWSE_URL/$key)"
  else
    echo "-"
  fi
}

# 임베드: 위에 이벤트(header), 그 아래 링크가 걸린 제목(title → url), 그리고 필드들
# PR 제목의 [JECT-123]이 마크다운 링크를 깨뜨리지 않도록 제목은 임베드 title로 넣는다 (최대 256자)
embed() {
  jq -n --arg header "$1" --argjson color "$2" --arg title "${3:0:256}" --arg url "$4" \
    --argjson fields "$5" \
    '{embeds: [{author: {name: $header}, title: $title, url: $url, color: $color,
       fields: $fields}],
      allowed_mentions: {parse: []}}'
}

field() {
  jq -n --arg name "$1" --arg value "${2:0:1000}" '{name: $name, value: $value, inline: true}'
}

# 필드 값이 비어 있으면 Discord가 거부하므로 "-"로 대체한다
nonempty() {
  if [[ -n "$1" ]]; then echo "$1"; else echo "-"; fi
}

# 배포가 실패한 뒤 서버 상태 (값은 deploy-dev.yml의 "자동 복구 결과 확인" 단계가 정한다)
server_state_text() {
  case "$1" in
    kept) echo "🟢 기존 버전 유지 (배포 전 실패)" ;;
    restored) echo "🟢 이전 버전으로 자동 복구됨" ;;
    restore_failed) echo "🔴 자동 복구 실패, 서버 확인 필요" ;;
    not_restored) echo "🔴 자동 복구 안 됨, 서버 확인 필요" ;;
    *) echo "🟡 확인 못 함, 서버 확인 필요" ;;
  esac
}

case "${KIND:-}" in
  deploy_success | deploy_failed)
    # 커밋 메시지는 첫 줄만 쓴다 (머지 커밋이면 PR 제목)
    subject=$(head -n 1 <<<"${COMMIT_MESSAGE:-}")
    first_pr_title=""
    first_pr_author=""
    pr_lines=""
    count=0
    while IFS=$'\t' read -r number title author; do
      [[ -z "${number:-}" ]] && continue
      count=$((count + 1))
      if [[ $count -eq 1 ]]; then
        first_pr_title="#$number $title"
        first_pr_author="$author"
      fi
      if [[ $count -le 5 ]]; then
        pr_lines+="#$number $title"$'\n'
      fi
    done <<<"${PRS_TSV:-}"
    if [[ $count -gt 5 ]]; then
      pr_lines+="외 $((count - 5))건"$'\n'
    fi
    pr_lines="${pr_lines%$'\n'}"

    embed_title="${first_pr_title:-$subject}"
    author="${first_pr_author:-${ACTOR:-}}"
    jira_source="${first_pr_title:-$subject}"

    if [[ "$KIND" == "deploy_success" ]]; then
      header="✅ dev 배포 성공"
      color=3066993 # 초록
    else
      header="🚨 dev 배포 실패"
      color=15158332 # 빨강
    fi
    if [[ "${TRIGGER:-}" == "workflow_dispatch" ]]; then
      header="$header (수동 실행)"
    fi

    fields=$(jq -s . \
      <(field "머지된 PR" "$(nonempty "$pr_lines")") \
      <(field "작성자" "$(nonempty "$author")") \
      <(field "Jira" "$(jira_link "$jira_source")") \
      <(field "커밋" "\`${COMMIT_SHA:0:7}\`") \
      <(field "소요 시간" "$(nonempty "${DURATION:-}")") \
      <(if [[ "$KIND" == "deploy_failed" ]]; then
        field "실패한 단계" "$(nonempty "${FAILED_STEP:-}")"
        field "서버 상태" "$(server_state_text "${SERVER_STATE:-}")"
      else
        echo '{"name":"서버","value":"https://dev-api.highfive-app.link","inline":true}'
      fi))
    payload=$(embed "$header" "$color" "$embed_title" "$RUN_URL" "$fields")
    ;;
  ci_failed)
    subject=$(head -n 1 <<<"$COMMIT_MESSAGE")
    fields=$(jq -s . \
      <(field "푸시한 사람" "$ACTOR") \
      <(field "Jira" "$(jira_link "$subject")"))
    payload=$(embed "🚨 $BRANCH CI가 실패했습니다" 15158332 "$subject" "$RUN_URL" "$fields")
    ;;
  *)
    echo "알 수 없는 KIND: ${KIND:-}" >&2
    exit 1
    ;;
esac

if [[ "${DRY_RUN:-}" == "1" ]]; then
  echo "$payload"
  exit 0
fi

# 알림이 실패해도 CI·배포 자체를 막지는 않도록 시크릿이 없으면 건너뛴다
if [[ -z "${DISCORD_WEBHOOK_URL:-}" ]]; then
  echo "::notice::DISCORD_WEBHOOK_URL 시크릿이 없어 알림을 건너뜁니다"
  exit 0
fi

curl -fsS -X POST -H "Content-Type: application/json" -d "$payload" "$DISCORD_WEBHOOK_URL"
echo "Discord 알림 전송: $KIND"
