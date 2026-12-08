-- 알림 페이지 (JECT-293, 기능명세서 #59).
-- 받는 사람 1명당 1행. 푸시 토글과 상관없이 항상 쌓인다(토글은 푸시 발송만 막는다).
-- 새 채팅 메시지는 메시지함 안 읽은 표시로 대신하므로 여기에 저장하지 않는다.
-- 알림 종류를 추가하면 새 마이그레이션에서 type enum을 MODIFY COLUMN으로 늘린다
create table notifications (
    id               bigint       not null auto_increment,
    receiver_user_id bigint       not null,
    type             enum ('ACCOUNT_OWNER_ASSIGNED','COMMENT_POSTED','CONCERT_INFO_UPDATED',
                           'CONCERT_INVITED','INQUIRY_RECEIVED','LEADER_DELEGATED',
                           'NOTICE_POSTED','NOTIFY_APPLICANTS_REMINDER','REFUND_INQUIRY_FORWARDED',
                           'REFUND_REQUESTED','SCHEDULE_CREATED','TICKET_CANCELED') not null,
    title            varchar(100) not null,
    body             varchar(300),
    -- 알림을 누르면 이동할 대상. 대상이 없는 알림은 둘 다 null
    target_type      enum ('BAND','CHAT_ROOM','CONCERT','TICKET_APPLICATION'),
    target_id        bigint,
    -- null이면 안 읽음
    read_at          datetime(6),
    created_at       datetime(6)  not null,
    updated_at       datetime(6)  not null,
    primary key (id),
    constraint fk_notifications_receiver
        foreign key (receiver_user_id) references users (id),
    -- 내 알림 최신순 페이지
    index idx_notifications_receiver_created (receiver_user_id, created_at desc, id desc),
    -- 안 읽은 알림 수, 모두 읽음
    index idx_notifications_receiver_unread (receiver_user_id, read_at)
) engine=InnoDB default charset=utf8mb4 collate=utf8mb4_unicode_ci;
