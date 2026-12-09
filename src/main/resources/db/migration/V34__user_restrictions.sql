-- 회원 이용 제한 이력 (JECT-280, 약관 제16조⑥, 기능명세서 #60).
-- 관리자 화면 없이 운영자가 DB SQL로 직접 INSERT(제한)·UPDATE lifted_at(해제)한다.
-- 누적 제재 이력을 행 단위로 보관하며, lifted_at IS NULL이고
-- restricted_until이 NULL(영구)이거나 현재 시각보다 미래인 행이 있으면 제한 중이다
create table user_restrictions (
    id               bigint       not null auto_increment,
    user_id          bigint       not null,
    -- 제한 사유. 비어 있으면 응답 시 기본 문구("운영 정책 위반")로 안내한다
    reason           varchar(200),
    -- 제한 종료 시각. NULL이면 영구 제한
    restricted_until datetime(6),
    -- 운영자가 수동 해제한 시각. NULL이면 해제되지 않음
    lifted_at        datetime(6),
    created_at       datetime(6)  not null default current_timestamp(6),
    updated_at       datetime(6)  not null default current_timestamp(6) on update current_timestamp(6),
    primary key (id),
    constraint fk_user_restrictions_user
        foreign key (user_id) references users (id),
    -- 활성 제한 조회 및 푸시 대상 일괄 필터용
    index idx_user_restrictions_user_lifted_until (user_id, lifted_at, restricted_until)
) engine=InnoDB default charset=utf8mb4 collate=utf8mb4_unicode_ci;
