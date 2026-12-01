-- 밴드 프로필의 SNS 링크·사진·영상 (JECT-268, 기능명세서 #6, ERD v2.6). V7은 채팅 FK(JECT-82)가 먼저 써서 V8
-- SNS 링크는 1개(bands.sns_url)에서 여러 개(최대 5개)로 바뀌어 별도 테이블로 옮긴다.
-- bands.sns_url은 값을 쓰는 API가 없어 항상 NULL이므로 옮길 데이터 없이 삭제한다

create table band_sns_links (
    id         bigint       not null auto_increment,
    band_id    bigint       not null,
    url        varchar(500) not null,
    -- 표시 순서 (0부터)
    sort_order integer      not null,
    primary key (id),
    constraint uk_band_sns_links_band_order unique (band_id, sort_order),
    constraint fk_band_sns_links_band foreign key (band_id) references bands (id)
) engine=InnoDB default charset=utf8mb4 collate=utf8mb4_unicode_ci;

-- 사진은 업로드한 이미지 주소, 영상은 링크만 (파일 업로드 없음)
create table band_media (
    id         bigint       not null auto_increment,
    band_id    bigint       not null,
    media_type enum ('PHOTO','VIDEO') not null,
    url        varchar(500) not null,
    -- 종류별 표시 순서 (0부터)
    sort_order integer      not null,
    primary key (id),
    constraint uk_band_media_band_type_order unique (band_id, media_type, sort_order),
    constraint fk_band_media_band foreign key (band_id) references bands (id)
) engine=InnoDB default charset=utf8mb4 collate=utf8mb4_unicode_ci;

alter table bands
    drop column sns_url;
