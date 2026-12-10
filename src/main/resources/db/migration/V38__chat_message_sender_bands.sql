-- 메시지를 보낸 대표자의 팀 (JECT-82, 기획서 #30). 두 팀 모두의 대표자면 메시지마다 두 팀 이름을 같이 보여 준다.
-- 보낸 시점의 팀을 남겨, 나중에 대표자가 바뀌어도 이전 메시지의 팀 표시는 그대로다 (#20)
create table chat_message_sender_bands (
                                           id         bigint not null auto_increment,
                                           message_id bigint not null,
                                           band_id    bigint not null,
                                           primary key (id),
                                           constraint uk_chat_message_sender_bands_message_band unique (message_id, band_id),
                                           constraint fk_chat_message_sender_bands_message foreign key (message_id) references chat_messages (id),
                                           constraint fk_chat_message_sender_bands_band foreign key (band_id) references bands (id)
) engine=InnoDB default charset=utf8mb4 collate=utf8mb4_unicode_ci;

-- 기존 메시지는 보낸 밴드 하나로 채운다. 밴드 행이 없는 메시지는 건너뛴다
insert into chat_message_sender_bands (message_id, band_id)
select m.id, m.sender_band_id
from chat_messages m
         join bands b on b.id = m.sender_band_id
where m.sender_band_id is not null;
