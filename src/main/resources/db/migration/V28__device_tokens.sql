-- 푸시 기기 토큰 (JECT-294, 기능명세서 #57).
-- 동시 로그인은 1대만 되므로 회원당 1행. 다른 기기에서 로그인해 등록하면 이 행을 새 토큰으로 바꾼다.
-- 같은 기기(같은 토큰)는 마지막으로 등록한 회원 1명에게만 남는다.
-- 로그아웃·탈퇴하면 행을 지운다
create table device_tokens (
    id           bigint       not null auto_increment,
    user_id      bigint       not null,
    platform     enum ('ANDROID','IOS') not null,
    -- FCM 등록 토큰
    token        varchar(512) not null,
    -- 마지막으로 등록·갱신한 시각 (오래된 토큰 정리용)
    last_used_at datetime(6)  not null,
    created_at   datetime(6)  not null,
    updated_at   datetime(6)  not null,
    primary key (id),
    constraint uk_device_tokens_user unique (user_id),
    constraint uk_device_tokens_token unique (token),
    constraint fk_device_tokens_user
        foreign key (user_id) references users (id)
) engine=InnoDB default charset=utf8mb4 collate=utf8mb4_unicode_ci;
