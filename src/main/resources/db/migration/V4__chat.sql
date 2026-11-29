-- 문의 채팅 (1단계). 참여자는 사람이 아니라 밴드다. 볼 수 있는 사람은 참여 밴드의 멤버, 입력할 수 있는 사람은 대표자
-- 밴드 id는 아직 임시 밴드(DummyBandStore)라 FK를 걸지 않는다 (JECT-253에서 연결)

create table chat_rooms (
                            id               bigint      not null auto_increment,
                            type             enum ('INQUIRY') not null,
                            recruit_post_id  bigint,
                            concert_id       bigint,
                            target_band_id   bigint      not null,
                            inquirer_band_id bigint      not null,
    -- 공고에서 온 문의만 값이 있다. 프로필 문의(2단계)는 NULL
                            inquiry_status   enum ('ACCEPTED','PENDING','REJECTED'),
                            last_message_id  bigint,
                            last_message_at  datetime(6),
                            version          bigint      not null,
                            created_at       datetime(6) not null,
                            updated_at       datetime(6) not null,
                            primary key (id),
                            constraint uk_chat_rooms_post_inquirer unique (recruit_post_id, inquirer_band_id),
                            constraint fk_chat_rooms_recruit_post foreign key (recruit_post_id) references recruit_posts (id),
                            constraint fk_chat_rooms_concert foreign key (concert_id) references concerts (id)
) engine=InnoDB default charset=utf8mb4 collate=utf8mb4_unicode_ci;

create index idx_chat_rooms_target_band on chat_rooms (target_band_id);
create index idx_chat_rooms_inquirer_band on chat_rooms (inquirer_band_id);

create table chat_messages (
                               id             bigint        not null auto_increment,
                               room_id        bigint        not null,
                               type           enum ('SYSTEM','TEXT') not null,
                               system_type    enum ('ACCEPTED','REJECTED'),
                               sender_user_id bigint,
                               sender_band_id bigint,
                               content        varchar(1000),
                               created_at     datetime(6)   not null,
                               primary key (id),
                               constraint fk_chat_messages_room foreign key (room_id) references chat_rooms (id)
) engine=InnoDB default charset=utf8mb4 collate=utf8mb4_unicode_ci;

create index idx_chat_messages_room_id on chat_messages (room_id, id);
