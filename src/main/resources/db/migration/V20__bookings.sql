-- 관객 신청과 티켓(QR) (JECT-103, 기능명세서 #35~37, #48)
-- 같은 페이지에 같은 번호로 진행 중인 신청은 하나만 둔다. 취소한 번호는 다시 신청할 수 있어
-- UNIQUE는 걸지 않고 서비스가 확인한다.
-- 판매 수량은 따로 세지 않고 취소되지 않은 신청의 수량 합으로 계산한다 (신청할 때 페이지 행 락으로 차례로 처리)

create table bookings (
                          id                bigint       not null auto_increment,
                          ticket_page_id    bigint       not null,
                          name              varchar(20)  not null,
    -- 숫자만 (01012345678)
                          phone             varchar(11)  not null,
    -- BCrypt 해시. 4자리 비밀번호 원래 값은 저장하지 않는다 (#36)
                          password_hash     varchar(60)  not null,
                          depositor_name    varchar(20)  not null,
                          quantity          integer      not null,
    -- 신청 당시 가격 x 수량. 무료 공연은 0
                          amount            integer      not null,
    -- NULL이면 초대 밴드 "선택 안함"
                          invited_band_id   bigint,
                          pay_type          enum ('ONLINE','ONSITE') not null,
                          status            enum ('CANCELED','ENTERED','ONSITE','PAID','PAYMENT_PENDING') not null,
    -- 취소된 신청만 값이 있다 (#42)
                          cancel_state      enum ('CANCEL_DONE','PAYMENT_CHECK_NEEDED','REFUND_NEEDED'),
                          privacy_agreed_at datetime(6)  not null,
                          paid_at           datetime(6),
    -- 입금 확인한 사람. 무료 공연은 NULL
                          paid_by           bigint,
                          canceled_at       datetime(6),
                          created_at        datetime(6)  not null,
                          updated_at        datetime(6)  not null,
                          primary key (id),
                          constraint fk_bookings_ticket_page foreign key (ticket_page_id) references ticket_pages (id),
                          index idx_bookings_page_phone (ticket_page_id, phone),
                          index idx_bookings_page_status (ticket_page_id, status)
) engine=InnoDB default charset=utf8mb4 collate=utf8mb4_unicode_ci;

-- 1매당 QR 1개 (#45). 입금 완료·현장 상태가 될 때 수량만큼 만든다
create table tickets (
                         id          bigint      not null auto_increment,
                         booking_id  bigint      not null,
                         qr_token    varchar(32) not null,
                         entered_at  datetime(6),
                         entered_by  bigint,
                         created_at  datetime(6) not null,
                         updated_at  datetime(6) not null,
                         primary key (id),
                         constraint uk_tickets_qr_token unique (qr_token),
                         constraint fk_tickets_booking foreign key (booking_id) references bookings (id)
) engine=InnoDB default charset=utf8mb4 collate=utf8mb4_unicode_ci;
