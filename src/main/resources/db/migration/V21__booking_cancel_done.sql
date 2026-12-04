-- 취소 건 처리 상태를 '취소 완료'로 바꾼 사람과 시각 (JECT-114, 기능명세서 #42 "처리한 시각을 기록한다")
alter table bookings
    add column cancel_done_at datetime(6) null after canceled_at,
    add column cancel_done_by bigint      null after cancel_done_at;
