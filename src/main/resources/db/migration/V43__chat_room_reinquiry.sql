-- 나간 문의방에 같은 공고·프로필로 다시 문의하면 새 채팅방을 만든다 (#22).
-- MySQL에 부분 UNIQUE가 없어, 열린 방만 값을 갖는 컬럼의 UNIQUE로 "열린 방은 하나"를 막는다.
-- 닫힌 방(한쪽이라도 나간 방)은 NULL이라 여럿이어도 걸리지 않는다 (recruit_posts.active_concert_id와 같은 방식)

-- 공고 문의: 열린 방만 recruit_post_id 값을 갖는 컬럼을 둔다
alter table chat_rooms
    add column open_recruit_post_id bigint null after recruit_post_id;

update chat_rooms
set open_recruit_post_id = recruit_post_id
where recruit_post_id is not null
  and target_left_at is null
  and inquirer_left_at is null;

-- 기존 UNIQUE가 recruit_post_id FK의 인덱스 역할도 하고 있어, 일반 인덱스를 먼저 만들고 지운다
create index idx_chat_rooms_recruit_post on chat_rooms (recruit_post_id);

alter table chat_rooms
drop index uk_chat_rooms_post_inquirer;

alter table chat_rooms
    add constraint uk_chat_rooms_open_post_inquirer unique (open_recruit_post_id, inquirer_band_id);

-- 프로필 문의: 이미 프로필 문의만 값을 갖는 profile_target_band_id(V14)를 닫힌 방에서는 NULL로 둔다
update chat_rooms
set profile_target_band_id = null
where profile_target_band_id is not null
  and (target_left_at is not null or inquirer_left_at is not null);
