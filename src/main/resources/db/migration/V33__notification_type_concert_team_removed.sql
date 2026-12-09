-- 참여 팀 내보내기 알림 종류 추가, 쓰지 않는 환불 문의 전달 알림 종류 제거 (JECT-306)
-- 환불 문의는 운영자 이메일로 받기로 해 앱에서 만들 일이 없고, 저장된 행도 없다
alter table notifications
    modify column type enum ('ACCOUNT_OWNER_ASSIGNED','COMMENT_POSTED','CONCERT_DELETED',
                             'CONCERT_INFO_UPDATED','CONCERT_INVITED','CONCERT_TEAM_REMOVED',
                             'INQUIRY_RECEIVED','LEADER_DELEGATED','NOTICE_POSTED',
                             'NOTIFY_APPLICANTS_REMINDER','REFUND_REQUESTED','SCHEDULE_CREATED',
                             'TICKET_CANCELED') not null;
