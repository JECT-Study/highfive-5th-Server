-- 밴드 이름·소개·연주 기간 규칙 변경과 팀원 파트 삭제 (JECT-266, 결정 #42·#90·#91·#92)
-- 이름: 최대 20자, 다른 밴드와 겹쳐도 된다 -> 중복을 막던 active_name과 UNIQUE를 없앤다
-- 소개: 필수 -> 비어 있던 기존 행은 빈 문자열로 채운 뒤 NOT NULL로 바꾼다
-- 연주 기간: 선택지에 OVER_5Y(5년 이상)를 더한다 (결정 #42)
-- 팀원 파트: 대표자가 지정하는 기능을 만들지 않아 band_members.position_code를 없앤다 (개인 프로필 포지션을 보여 준다)

alter table bands
    drop index uk_bands_active_name,
    drop column active_name;

alter table bands
    modify column name varchar(20) not null;

update bands set introduction = '' where introduction is null;

alter table bands
    modify column introduction varchar(200) not null;

alter table bands
    modify column career_level enum ('OVER_3Y','OVER_5Y','UNDER_1Y','Y1_TO_3') not null;

alter table band_members
    drop column position_code;
