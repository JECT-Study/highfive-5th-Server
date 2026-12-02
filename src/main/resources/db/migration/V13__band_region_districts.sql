-- 밴드 활동 지역: 시·도 1개 + 시·군·구 여러 개 (JECT-275, 결정 BE-DEC-94)
-- 1) 행정표준코드에서 광주광역시·전라남도가 전남광주통합특별시로 합쳐져 region_code를 JEONNAM_GWANGJU 하나로 바꾼다.
--    새 값을 먼저 enum에 넣고 옮긴 뒤 옛 값을 뺀다 (옛 값이 남은 행이 있으면 마지막 ALTER가 실패한다)
-- 2) 시·군·구는 band_region_districts에 둔다. district_code는 행정표준 시·군·구 5자리 또는 ALL("그 시·도 전체", 단독)
-- 3) 기존 밴드는 구 정보가 없어 ALL로 채운다

alter table bands
    modify column region_code enum ('BUSAN','CHUNGBUK','CHUNGNAM','DAEGU','DAEJEON','GANGWON','GWANGJU','GYEONGBUK','GYEONGGI','GYEONGNAM','INCHEON','JEJU','JEONBUK','JEONNAM','JEONNAM_GWANGJU','SEJONG','SEOUL','ULSAN') not null;

update bands set region_code = 'JEONNAM_GWANGJU' where region_code in ('GWANGJU', 'JEONNAM');

alter table bands
    modify column region_code enum ('BUSAN','CHUNGBUK','CHUNGNAM','DAEGU','DAEJEON','GANGWON','GYEONGBUK','GYEONGGI','GYEONGNAM','INCHEON','JEJU','JEONBUK','JEONNAM_GWANGJU','SEJONG','SEOUL','ULSAN') not null;

create table band_region_districts (
    id            bigint      not null auto_increment,
    band_id       bigint      not null,
    district_code varchar(20) not null,
    primary key (id),
    constraint uk_band_region_districts_band_district unique (band_id, district_code),
    constraint fk_band_region_districts_band foreign key (band_id) references bands (id)
) engine=InnoDB default charset=utf8mb4 collate=utf8mb4_unicode_ci;

insert into band_region_districts (band_id, district_code)
select id, 'ALL' from bands;
