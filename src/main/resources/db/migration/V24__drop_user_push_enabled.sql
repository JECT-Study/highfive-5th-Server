-- 푸시 전체 토글(push_enabled)을 없앤다 (JECT-287).
-- 알림 수신 설정은 항목별 토글 4개(push_chat·push_invite·push_concert·push_ticket_enabled)만 둔다.
ALTER TABLE users DROP COLUMN push_enabled;
