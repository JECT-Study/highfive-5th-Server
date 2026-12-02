-- 피드 글·밴드·링크·첨부 (JECT-229, 기능명세서 #26, ERD v10). 댓글·반응 테이블은 JECT-230이 만든다
-- 피드는 hard delete(D15)라 글을 지우면 딸린 행도 함께 지워지도록 post_id FK에 ON DELETE CASCADE를 둔다
-- ERD의 feed_attachments.file_url은 API가 fileKey를 주고받아 file_key로 바꿨고 file_name·sort_order를 더했다

create table feed_posts (
    id             bigint        not null auto_increment,
    concert_id     bigint        not null,
    author_user_id bigint        not null,
    is_notice      bit           not null,
    visibility     enum ('ALL','TEAM') not null,
    title          varchar(100)  not null,
    -- 본문 한도 2000자 (ERD는 TEXT지만 엔티티 String 매핑과 맞추려고 VARCHAR)
    body           varchar(2000) not null,
    -- 낙관적 락 버전(JPA @Version). 컬렉션만 바뀐 수정에도 UPDATE가 나가 updated_at이 갱신되게 한다
    version        bigint        not null,
    created_at     datetime(6)   not null,
    updated_at     datetime(6)   not null,
    primary key (id),
    constraint fk_feed_posts_concert foreign key (concert_id) references concerts (id),
    constraint fk_feed_posts_author foreign key (author_user_id) references users (id),
    -- 공연별 목록(JECT-231)이 최신순으로 읽는다
    index idx_feed_posts_concert_created (concert_id, created_at)
) engine=InnoDB default charset=utf8mb4 collate=utf8mb4_unicode_ci;

create table feed_post_bands (
    post_id bigint not null,
    band_id bigint not null,
    primary key (post_id, band_id),
    constraint fk_feed_post_bands_post foreign key (post_id) references feed_posts (id) on delete cascade,
    constraint fk_feed_post_bands_band foreign key (band_id) references bands (id)
) engine=InnoDB default charset=utf8mb4 collate=utf8mb4_unicode_ci;

create table feed_post_links (
    id         bigint       not null auto_increment,
    post_id    bigint       not null,
    url        varchar(500) not null,
    sort_order integer      not null,
    primary key (id),
    constraint fk_feed_post_links_post foreign key (post_id) references feed_posts (id) on delete cascade
) engine=InnoDB default charset=utf8mb4 collate=utf8mb4_unicode_ci;

create table feed_attachments (
    id         bigint       not null auto_increment,
    post_id    bigint       not null,
    kind       enum ('IMAGE','FILE') not null,
    file_key   varchar(500) not null,
    -- FILE일 때만 값이 있다
    file_name  varchar(255),
    -- 업로드 연동 전에는 항상 NULL
    size_bytes bigint,
    -- 사진이 먼저, 이어서 파일 순서. 사진 첫 장이 목록 썸네일
    sort_order integer      not null,
    primary key (id),
    constraint fk_feed_attachments_post foreign key (post_id) references feed_posts (id) on delete cascade
) engine=InnoDB default charset=utf8mb4 collate=utf8mb4_unicode_ci;
