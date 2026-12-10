-- 문의방 나가기는 사람이 아니라 방의 한쪽(밴드)에 저장한다 (#22).
-- 문의방은 양쪽 밴드의 지금 대표자끼리의 1:1이라, 대표자를 위임해도 나간 상태가 새 대표자에게 이어져야 한다
alter table chat_rooms
    add column target_left_at   datetime(6) null,
    add column inquirer_left_at datetime(6) null;
