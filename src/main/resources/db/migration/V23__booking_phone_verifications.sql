-- 비밀번호 분실 문자 인증 (JECT-113, 기능명세서 #39)
-- 인증번호는 3분 동안 유효하고, 3번 틀리면 5분 동안 잠근다.
-- 인증에 성공하면 재설정 토큰을 주고, 10분 안에 한 번만 새 비밀번호를 정할 수 있다
create table booking_phone_verifications (
                                             id             bigint      not null auto_increment,
                                             ticket_page_id bigint      not null,
    -- 숫자만 (01012345678)
                                             phone          varchar(11) not null,
                                             code           varchar(6)  not null,
                                             expires_at     datetime(6) not null,
                                             failed_count   integer     not null,
                                             locked_until   datetime(6),
                                             verified_at    datetime(6),
                                             reset_token    varchar(32),
                                             used_at        datetime(6),
                                             created_at     datetime(6) not null,
                                             updated_at     datetime(6) not null,
                                             primary key (id),
                                             constraint uk_booking_phone_verifications_reset_token unique (reset_token),
                                             constraint fk_booking_phone_verifications_ticket_page
                                                 foreign key (ticket_page_id) references ticket_pages (id),
                                             index idx_booking_phone_verifications_page_phone (ticket_page_id, phone)
) engine=InnoDB default charset=utf8mb4 collate=utf8mb4_unicode_ci;
