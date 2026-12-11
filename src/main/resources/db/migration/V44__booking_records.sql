-- 공연 종료 후 6개월이 지나 관객 개인정보를 파기할 때, 거래 기록을 떼어 보관한다 (JECT-105, 기능명세서 #56)
-- 약관 제32조(처리·파기) ⑤⑥, 제37조(보존 기록). 관객 이름·번호·입금자명·비밀번호는 넣지 않는다.
-- 한 신청에서 보관 기간이 다른 기록은 행을 나눈다
--   CONTRACT_PAYMENT: 계약·청약철회(신청·취소), 대금결제·재화 공급(입금 확인·QR 발급·입장) - 5년
--   DISPUTE: 불만·분쟁 처리(취소 처리 상태와 처리 내역) - 3년
-- retain_until이 지나면 행을 지운다. 원래 신청은 지워지므로 booking_id에 외래 키를 걸지 않는다
create table booking_records (
                                 id                  bigint      not null auto_increment,
                                 record_type         enum ('CONTRACT_PAYMENT','DISPUTE') not null,
                                 booking_id          bigint      not null,
                                 ticket_page_id      bigint      not null,
                                 concert_id          bigint      not null,
                                 quantity            integer     not null,
                                 amount              integer     not null,
                                 pay_type            enum ('ONLINE','ONSITE') not null,
                                 status              enum ('CANCELED','ENTERED','ONSITE','PAID','PAYMENT_PENDING') not null,
                                 applied_at          datetime(6) not null,
    -- CONTRACT_PAYMENT에 채운다
                                 invited_band_id     bigint,
                                 paid_at             datetime(6),
                                 paid_by             bigint,
                                 issued_ticket_count integer,
                                 entered_count       integer,
                                 last_entered_at     datetime(6),
    -- 취소 시각은 두 종류 모두, 처리 상태와 처리 내역은 DISPUTE에 채운다
                                 canceled_at         datetime(6),
                                 cancel_state        enum ('CANCEL_DONE','PAYMENT_CHECK_NEEDED','REFUND_NEEDED'),
                                 cancel_done_at      datetime(6),
                                 cancel_done_by      bigint,
                                 retain_until        date        not null,
                                 created_at          datetime(6) not null,
                                 updated_at          datetime(6) not null,
                                 primary key (id),
                                 index idx_booking_records_retain_until (retain_until)
) engine=InnoDB default charset=utf8mb4 collate=utf8mb4_unicode_ci;

-- 개인정보(예금주·계좌번호·문의처)를 지운 시각. 공연 정보와 거래 조건(표시·광고 기록)은 남긴다
alter table ticket_pages
    add column personal_info_purged_at datetime(6) null after deactivated_at;
