-- 밴드 이름·소개 규칙 변경 (JECT-266, 결정 #90·#91)
-- 이름: 최대 20자, 다른 밴드와 겹쳐도 된다 -> 중복을 막던 active_name과 UNIQUE를 없앤다
-- 소개: 필수 -> 비어 있던 기존 행은 빈 문자열로 채운 뒤 NOT NULL로 바꾼다

alter table bands
    drop index uk_bands_active_name,
    drop column active_name;

alter table bands
    modify column name varchar(20) not null;

update bands set introduction = '' where introduction is null;

alter table bands
    modify column introduction varchar(200) not null;
