-- 채팅방의 밴드 id를 실제 밴드에 연결한다 (JECT-82, V4에서 미뤄 둔 FK)
-- V4~V6 사이 dev에서 만든 채팅방은 임시 밴드 번호(1~5)라 실제 밴드와 맞지 않는다.
-- 아직 운영 데이터가 없고 dev 테스트 데이터뿐이라 지우고 FK를 건다
delete from chat_messages;
delete from chat_rooms;

alter table chat_rooms
    add constraint fk_chat_rooms_target_band foreign key (target_band_id) references bands (id);

alter table chat_rooms
    add constraint fk_chat_rooms_inquirer_band foreign key (inquirer_band_id) references bands (id);
