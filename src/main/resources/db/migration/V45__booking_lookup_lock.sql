-- 내 티켓 조회·취소 비밀번호 5회 실패 시 30분 잠금
alter table bookings
    add column lookup_failed_count int         not null default 0,
    add column lookup_locked_until datetime(6) null;
