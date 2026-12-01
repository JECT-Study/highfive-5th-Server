-- 팀별 셋리스트 곡 (JECT-228, 기능명세서 #25, ERD v10). 곡을 넣고 고치는 API는 JECT-234
-- 곡 종류·track_id·곡 길이 컬럼은 음악 API 연동(JECT-236)이 정해지면 234가 ALTER TABLE로 더한다
-- UNIQUE는 걸지 않는다: 통째로 바꾸는 저장(1.8)에서 JPA가 INSERT를 DELETE보다 먼저 보내도 위반이 나지 않게.
-- 순서가 겹치지 않게 하는 것은 서비스(JECT-234)가 맡는다

create table setlist_items (
    id              bigint       not null auto_increment,
    concert_team_id bigint       not null,
    song_title      varchar(100) not null,
    -- 직접 입력한 곡은 NULL
    artist          varchar(100),
    -- 팀 안의 곡 순서 (1부터)
    play_order      integer      not null,
    primary key (id),
    constraint fk_setlist_items_concert_team foreign key (concert_team_id) references concert_teams (id),
    index idx_setlist_items_team_order (concert_team_id, play_order)
) engine=InnoDB default charset=utf8mb4 collate=utf8mb4_unicode_ci;
