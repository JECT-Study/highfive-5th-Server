-- 밴드와 밴드 소속 (JECT-71, 결정 #23·#70·#90·#91)
-- 공연(concert_teams.band_id, concerts.host_band_id)은 아직 임시 밴드를 쓰고 있어 FK를 걸지 않는다 (JECT-253에서 연결)

create table bands (
    id                    bigint       not null auto_increment,
    -- 한글·영문·숫자 1~10자. 영문 대소문자를 구분한다
    name                  varchar(10) collate utf8mb4_bin not null,
    -- 살아 있는 밴드만 name과 같은 값, 삭제하면 NULL. 살아 있는 밴드끼리 이름이 겹치지 않게 막는다 (결정 #90)
    active_name           varchar(10) collate utf8mb4_bin,
    career_level          enum ('OVER_3Y','UNDER_1Y','Y1_TO_3') not null,
    -- 생성 때 입력한 팀원 수 (1~20). 실제 합류 인원과 별개
    declared_member_count integer      not null,
    region_code           enum ('BUSAN','CHUNGBUK','CHUNGNAM','DAEGU','DAEJEON','GANGWON','GWANGJU','GYEONGBUK','GYEONGGI','GYEONGNAM','INCHEON','JEJU','JEONBUK','JEONNAM','SEJONG','SEOUL','ULSAN') not null,
    introduction          varchar(200),
    profile_image_url     varchar(500),
    sns_url               varchar(500),
    -- 방 코드: 영문 대문자+숫자 4자리, 재발급 없음 (결정 #70)
    invite_code           varchar(4) collate utf8mb4_bin not null,
    created_by_user_id    bigint       not null,
    status                enum ('ACTIVE','DELETED') not null,
    deleted_at            datetime(6),
    created_at            datetime(6)  not null,
    updated_at            datetime(6)  not null,
    primary key (id),
    constraint uk_bands_active_name unique (active_name),
    constraint uk_bands_invite_code unique (invite_code)
) engine=InnoDB default charset=utf8mb4 collate=utf8mb4_unicode_ci;

create table band_members (
    id            bigint      not null auto_increment,
    band_id       bigint      not null,
    user_id       bigint      not null,
    role          enum ('LEADER','MEMBER') not null,
    -- 이 밴드에서 맡은 파트 (대표자가 지정, 지정 전 NULL)
    position_code enum ('BASS','CUSTOM','DRUM','GUITAR','KEYBOARD','VOCAL'),
    status        enum ('ACTIVE','LEFT') not null,
    joined_at     datetime(6) not null,
    left_at       datetime(6),
    -- 역할 위임·파트 지정·재합류로 바뀌는 행이라 생성·수정 시각을 남긴다
    created_at    datetime(6) not null,
    updated_at    datetime(6) not null,
    primary key (id),
    constraint uk_band_members_band_user unique (band_id, user_id),
    constraint fk_band_members_band foreign key (band_id) references bands (id),
    constraint fk_band_members_user foreign key (user_id) references users (id)
) engine=InnoDB default charset=utf8mb4 collate=utf8mb4_unicode_ci;

create table band_genres (
    id          bigint      not null auto_increment,
    band_id     bigint      not null,
    genre_code  enum ('ETC','INDIE','JAZZ','METAL','POP','PUNK','ROCK') not null,
    -- 장르 기타(ETC) 행에만 직접 입력 값
    custom_name varchar(10),
    primary key (id),
    constraint uk_band_genres_band_genre unique (band_id, genre_code),
    constraint fk_band_genres_band foreign key (band_id) references bands (id)
) engine=InnoDB default charset=utf8mb4 collate=utf8mb4_unicode_ci;

create table band_positions (
    id            bigint      not null auto_increment,
    band_id       bigint      not null,
    position_code enum ('BASS','CUSTOM','DRUM','GUITAR','KEYBOARD','VOCAL') not null,
    -- 포지션 직접입력(CUSTOM) 행에만 직접 입력 값
    custom_name   varchar(10),
    primary key (id),
    constraint uk_band_positions_band_position unique (band_id, position_code),
    constraint fk_band_positions_band foreign key (band_id) references bands (id)
) engine=InnoDB default charset=utf8mb4 collate=utf8mb4_unicode_ci;
