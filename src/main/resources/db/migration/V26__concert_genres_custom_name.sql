-- 복합 PK(concert_id, genre_code)를 id PK + UNIQUE로 바꾸고 직접 입력 값(custom_name)을 더한다 (JECT-252, D17).
-- fk_concert_genres_concert가 PK 인덱스를 쓰고 있어, 같은 문장에서 UNIQUE를 만들어야 FK 오류가 나지 않는다
alter table concert_genres
    drop primary key,
    add column id bigint not null auto_increment first,
    add primary key (id),
    -- 장르 기타(ETC) 행에만 직접 입력 값
    add column custom_name varchar(10) after genre_code,
    add constraint uk_concert_genres_concert_genre unique (concert_id, genre_code);
