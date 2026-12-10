-- 신고 (JECT-82, 기획서 #60). 채팅방, 밴드 프로필, 모집 공고, 피드 게시글, 댓글을 같은 테이블에 받는다.
-- 지금은 채팅방 신고만 쓰고, 다른 대상은 각 담당이 API를 붙인다 (대상 종류는 미리 넣어 둔다)
create table reports (
                         id                   bigint      not null auto_increment,
                         reporter_user_id     bigint      not null,
                         target_type          enum ('CHAT_ROOM','BAND','RECRUIT_POST','FEED_POST','FEED_COMMENT') not null,
                         target_id            bigint      not null,
    -- 피신고 밴드. 채팅방은 문의방의 상대 밴드, 공연 채팅방은 비어 있다
                         reported_band_id     bigint,
                         reason               enum ('SPAM_AD','ABUSE_HARASSMENT','OBSCENE_VIOLENT','IMPERSONATION','ETC') not null,
    -- 기타 사유의 직접 입력 내용. 기타가 아니면 비어 있다
                         reason_detail        varchar(100),
    -- 채팅방 신고: 신고 시점의 마지막 메시지. 메시지는 고치거나 지우지 않으므로
    -- 이 id 이하 최근 20개가 신고 당시의 최근 메시지다 (운영 메일에 넣는다)
                         chat_last_message_id bigint,
                         created_at           datetime(6) not null,
                         primary key (id),
                         constraint fk_reports_reporter foreign key (reporter_user_id) references users (id)
) engine=InnoDB default charset=utf8mb4 collate=utf8mb4_unicode_ci;

create index idx_reports_target on reports (target_type, target_id);
