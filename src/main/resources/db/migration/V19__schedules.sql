-- 일정 (JECT-232, 기능명세서 #28, ERD v11). 일정은 hard delete(D15)라 일정을 지우면 schedule_bands도 함께 지워지도록
-- schedule_id FK에 ON DELETE CASCADE를 둔다. 컬럼 이름 schedule_date는 date가 예약어라서다

create table schedules (
    id             bigint       not null auto_increment,
    concert_id     bigint       not null,
    author_user_id bigint       not null,
    title          varchar(100) not null,
    kind           enum ('PRACTICE','REHEARSAL','MEETING','ETC') not null,
    description    varchar(200),
    schedule_date  date         not null,
    start_time     time,
    end_time       time,
    place          varchar(200),
    visibility     enum ('ALL','TEAM') not null,
    -- 낙관적 락 버전(JPA @Version). 밴드만 바뀐 수정에도 UPDATE가 나가 updated_at이 갱신되게 한다 (피드 V11과 같음)
    version        bigint       not null,
    created_at     datetime(6)  not null,
    updated_at     datetime(6)  not null,
    primary key (id),
    constraint fk_schedules_concert foreign key (concert_id) references concerts (id),
    constraint fk_schedules_author foreign key (author_user_id) references users (id),
    -- 월간 조회가 공연별로 한 달 범위를 읽는다
    index idx_schedules_concert_date (concert_id, schedule_date)
) engine=InnoDB default charset=utf8mb4 collate=utf8mb4_unicode_ci;

create table schedule_bands (
    schedule_id bigint not null,
    band_id     bigint not null,
    primary key (schedule_id, band_id),
    constraint fk_schedule_bands_schedule foreign key (schedule_id) references schedules (id) on delete cascade,
    constraint fk_schedule_bands_band foreign key (band_id) references bands (id)
) engine=InnoDB default charset=utf8mb4 collate=utf8mb4_unicode_ci;
