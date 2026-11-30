-- ChatRoomRepositoryTest 전용. 공연의 주최 밴드 FK(V6) 때문에 ConcertFixture.HOST_BAND_ID(3)인 밴드를 넣는다
-- 채팅 테스트는 채팅 담당 PR에서 실제 밴드로 바꿀 때까지 건드리지 않기로 해서 SQL로 맞춘다. 그때 이 파일도 지운다
insert into bands (id, name, career_level, declared_member_count, region_code, introduction,
                   invite_code, created_by_user_id, status, created_at, updated_at)
values (3, 'host3', 'Y1_TO_3', 4, 'SEOUL', '소개', 'H003', 1, 'ACTIVE', now(6), now(6));
