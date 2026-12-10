-- 채팅방별 알림 끄기 (JECT-82, 기획서 #22·#57). 사람마다 방별로 저장한다.
-- 기존 행은 모두 알림 켜짐(0)으로 시작한다. 행이 없는 방도 켜짐으로 본다
alter table chat_room_user_states
    add column muted bit not null default 0 after left_at;
