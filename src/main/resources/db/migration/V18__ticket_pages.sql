-- 티켓 신청 페이지 (JECT-번호, 기능명세서 #31~34, #44)
-- 공연마다 활성 페이지는 하나다. 다시 만들기(#34)를 하면 이전 페이지의 deactivated_at을 채우고 새 행을 만든다.
-- 활성 페이지가 하나뿐인지는 지금은 서비스가 확인한다 (DB 제약은 나중에 더한다)
-- 공연 정보는 생성 시점 값을 concert_snapshot(JSON 문자열)에 복사한다. 이후 공연을 고쳐도 신청 페이지는 바뀌지 않는다 (#31)

create table ticket_pages (
                              id                    bigint        not null auto_increment,
                              concert_id            bigint        not null,
    -- 관객용 링크에 들어가는 추측하기 어려운 값
                              slug                  varchar(32)   not null,
                              status                enum ('CLOSED','PAUSED','SELLING') not null,
    -- NULL이면 무료 공연
                              price                 integer,
                              sales_limit           integer       not null,
    -- 기본값은 공연 시작. 무료 공연도 신청 취소 마감으로 쓴다
                              cancel_deadline       datetime(6),
                              bank_name             varchar(30)   not null,
                              account_number        varchar(30)   not null,
                              account_holder        varchar(30)   not null,
    -- 둘 중 하나 이상 있어야 한다 (서비스가 확인)
                              contact_phone         varchar(20),
                              contact_link          varchar(500),
                              intro                 varchar(2000),
                              notice                varchar(2000),
                              concert_snapshot      text          not null,
    -- 기본값은 페이지를 만든 주최 대표자 (#44)
                              account_owner_user_id bigint        not null,
                              created_by            bigint        not null,
    -- NULL이면 활성 페이지
                              deactivated_at        datetime(6),
                              created_at            datetime(6)   not null,
                              updated_at            datetime(6)   not null,
                              primary key (id),
                              constraint uk_ticket_pages_slug unique (slug),
                              constraint fk_ticket_pages_concert foreign key (concert_id) references concerts (id),
                              index idx_ticket_pages_concert (concert_id, deactivated_at)
) engine=InnoDB default charset=utf8mb4 collate=utf8mb4_unicode_ci;
