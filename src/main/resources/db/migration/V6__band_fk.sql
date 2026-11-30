-- 공연·참여 팀의 밴드 id를 실제 밴드에 연결한다 (JECT-253, V3에서 미뤄 둔 FK). 채팅 FK는 채팅 교체 PR에서 건다
-- bands에 없는 band_id가 남아 있으면 이 마이그레이션이 실패한다. 적용 전에 아래로 확인한다
--   select id, host_band_id from concerts where host_band_id not in (select id from bands);
--   select id, band_id from concert_teams where band_id not in (select id from bands);

alter table concerts
    add constraint fk_concerts_host_band foreign key (host_band_id) references bands (id);

alter table concert_teams
    add constraint fk_concert_teams_band foreign key (band_id) references bands (id);
