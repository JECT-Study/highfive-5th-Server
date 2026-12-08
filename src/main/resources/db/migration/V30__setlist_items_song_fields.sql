-- 셋리스트 곡 종류·Spotify 정보 (JECT-234, D16·D19). 기존 행은 곡을 쓰는 API가 없었으므로 ORIGINAL로 둔다.
-- SEARCHED 곡의 track_id·duration_seconds·album_image_url은 공연이 끝나면 행째 지운다
alter table setlist_items
    add column song_type        varchar(10) not null default 'ORIGINAL',
    add column track_id         varchar(50),
    add column duration_seconds integer,
    add column album_image_url  varchar(500);
