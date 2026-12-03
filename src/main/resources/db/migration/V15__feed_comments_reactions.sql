-- 피드 댓글·반응 (JECT-230, 기능명세서 #26, ERD v11). 피드는 hard delete(D15)라 글을 지우면 댓글·반응도 지워지도록
-- post_id FK에 ON DELETE CASCADE를 둔다. 댓글은 수정이 없어 updated_at이 없다

create table feed_comments (
    id             bigint        not null auto_increment,
    post_id        bigint        not null,
    author_user_id bigint        not null,
    body           varchar(1000) not null,
    created_at     datetime(6)   not null,
    primary key (id),
    constraint fk_feed_comments_post foreign key (post_id) references feed_posts (id) on delete cascade,
    constraint fk_feed_comments_author foreign key (author_user_id) references users (id),
    -- 글별 댓글 목록(오래된순)이 읽는다
    index idx_feed_comments_post (post_id, id)
) engine=InnoDB default charset=utf8mb4 collate=utf8mb4_unicode_ci;

-- (post_id, user_id) 복합 PK가 "1인 1회"를 보장한다
create table feed_reactions (
    post_id    bigint      not null,
    user_id    bigint      not null,
    created_at datetime(6) not null,
    primary key (post_id, user_id),
    constraint fk_feed_reactions_post foreign key (post_id) references feed_posts (id) on delete cascade,
    constraint fk_feed_reactions_user foreign key (user_id) references users (id)
) engine=InnoDB default charset=utf8mb4 collate=utf8mb4_unicode_ci;
