-- 차단 (JECT-82, 기획서 #60). 문의 채팅방에서 상대 밴드 대표자(사람)를 차단한다.
-- 계정 단위라 대표자를 위임해도 넘어가지 않는다. 차단한 사이에는 서로 새 문의를 보낼 수 없다.
-- 차단 목록·해제는 MVP 제외
create table user_blocks (
                             id              bigint      not null auto_increment,
                             blocker_user_id bigint      not null,
                             blocked_user_id bigint      not null,
                             created_at      datetime(6) not null,
                             primary key (id),
                             constraint uk_user_blocks_blocker_blocked unique (blocker_user_id, blocked_user_id),
                             constraint fk_user_blocks_blocker foreign key (blocker_user_id) references users (id),
                             constraint fk_user_blocks_blocked foreign key (blocked_user_id) references users (id)
) engine=InnoDB default charset=utf8mb4 collate=utf8mb4_unicode_ci;

-- 차단한 문의 채팅방은 차단한 사람에게서 숨긴다. 상대가 메시지를 보내도 다시 나타나지 않고 푸시도 가지 않는다
alter table chat_room_user_states
    add column blocked bit not null default 0 after muted;
