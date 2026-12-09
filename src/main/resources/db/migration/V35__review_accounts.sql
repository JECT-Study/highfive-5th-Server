-- 스토어 심사 테스터용 로그인 계정 (JECT-282).
-- 관리자 화면 없이 운영자가 DB SQL로 직접 INSERT한다. 비밀번호는 BCrypt 해시만 저장하고,
-- 로그인하면 연결된 회원(user_id)으로 서비스 토큰을 발급한다. 회원은 미리 약관·프로필·밴드를 채워 둔다
create table review_accounts (
    id            bigint       not null auto_increment,
    login_id      varchar(50)  not null collate utf8mb4_bin,
    password_hash varchar(100) not null,
    user_id       bigint       not null,
    created_at    datetime(6)  not null default current_timestamp(6),
    updated_at    datetime(6)  not null default current_timestamp(6) on update current_timestamp(6),
    primary key (id),
    constraint uk_review_accounts_login_id unique (login_id),
    constraint uk_review_accounts_user unique (user_id),
    constraint fk_review_accounts_user
        foreign key (user_id) references users (id)
) engine=InnoDB default charset=utf8mb4 collate=utf8mb4_unicode_ci;
