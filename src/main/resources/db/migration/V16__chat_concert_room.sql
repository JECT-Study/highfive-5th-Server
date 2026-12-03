-- 공연 채팅방 (JECT-82): 공연마다 하나, 참여 팀 대표자 채팅. 참여 밴드는 저장하지 않고
-- concert_teams의 JOINED 팀으로 요청마다 계산한다 (공연에서 빠지면 자동으로 방에서도 빠진다)

-- 방 종류에 CONCERT 추가. MySQL ENUM이라 MODIFY가 필요하다
alter table chat_rooms
    modify column type enum ('CONCERT','INQUIRY') not null;

-- 공연 채팅방에는 공고 밴드·문의 밴드가 없다
alter table chat_rooms
    modify column target_band_id bigint null;

alter table chat_rooms
    modify column inquirer_band_id bigint null;

-- 공연 채팅방만 concert_id와 같은 값을 갖는다. 공고 문의방도 concert_id를 가지며 한 공연에 여럿이라
-- (type, concert_id) UNIQUE로는 막을 수 없어, 이 컬럼의 UNIQUE로 공연당 방 하나를 막는다
alter table chat_rooms
    add column concert_room_concert_id bigint after profile_target_band_id;

alter table chat_rooms
    add constraint uk_chat_rooms_concert_room unique (concert_room_concert_id);

-- 이미 다른 팀이 합류한 공연(주최 포함 JOINED 2팀 이상)에는 방을 만들어 둔다.
-- 앞으로는 수락으로 첫 팀이 합류할 때 만든다
insert into chat_rooms (type, concert_id, concert_room_concert_id, version, created_at, updated_at)
select 'CONCERT', c.id, c.id, 0, now(6), now(6)
from concerts c
where c.deleted_at is null
  and (select count(*) from concert_teams t
       where t.concert_id = c.id and t.status = 'JOINED') >= 2;
