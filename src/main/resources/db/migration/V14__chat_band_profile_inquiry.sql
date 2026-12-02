-- 밴드 프로필 문의(공고 없는 문의, JECT-82). 공고 문의와 같은 chat_rooms에 저장하되
-- recruit_post_id·concert_id·inquiry_status 없이 만든다 (수락·거절이 없다)
-- 프로필 문의만 profile_target_band_id(= target_band_id)를 채워, 같은 밴드가 같은 밴드 프로필에
-- 여러 번 문의해도 방이 하나만 생기게 한다. 공고 문의는 NULL이라 이 UNIQUE에 걸리지 않는다
-- (bands.active_name, recruit_posts.active_concert_id와 같은 방식)

alter table chat_rooms
    add column profile_target_band_id bigint after inquirer_band_id;

alter table chat_rooms
    add constraint uk_chat_rooms_profile_inquirer unique (profile_target_band_id, inquirer_band_id);
