-- 공연 삭제 알림(JECT-255, #57) 종류 추가
alter table notifications
    modify column type enum ('ACCOUNT_OWNER_ASSIGNED','COMMENT_POSTED','CONCERT_DELETED',
                             'CONCERT_INFO_UPDATED','CONCERT_INVITED','INQUIRY_RECEIVED',
                             'LEADER_DELEGATED','NOTICE_POSTED','NOTIFY_APPLICANTS_REMINDER',
                             'REFUND_INQUIRY_FORWARDED','REFUND_REQUESTED','SCHEDULE_CREATED',
                             'TICKET_CANCELED') not null;
