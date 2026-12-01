-- 채팅방 사용자별 상태 (JECT-82): 어디까지 읽었는지, 나갔는지.
-- 권한은 밴드 단위지만 읽음·나가기는 사람마다 다르다.
-- 행은 처음 읽거나 나갈 때 만든다. 행이 없으면 하나도 안 읽었고 나가지 않은 것이다

create table chat_room_user_states (
                                       id                   bigint      not null auto_increment,
                                       room_id              bigint      not null,
                                       user_id              bigint      not null,
    -- 어디까지 읽었는지. chat_rooms.last_message_id처럼 메시지와 서로 얽히지 않게 FK 없이 id만 둔다
                                       last_read_message_id bigint,
    -- 나간 시각. 이 뒤로 새 메시지가 오면 메시지함에 다시 보인다
                                       left_at              datetime(6),
                                       created_at           datetime(6) not null,
                                       updated_at           datetime(6) not null,
                                       primary key (id),
                                       constraint uk_chat_room_user_states_room_user unique (room_id, user_id),
                                       constraint fk_chat_room_user_states_room foreign key (room_id) references chat_rooms (id),
                                       constraint fk_chat_room_user_states_user foreign key (user_id) references users (id)
) engine=InnoDB default charset=utf8mb4 collate=utf8mb4_unicode_ci;
