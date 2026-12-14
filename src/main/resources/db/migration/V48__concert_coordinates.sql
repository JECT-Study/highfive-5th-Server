-- 공연 장소 좌표(카카오 y=위도, x=경도). 앱이 보낸 값을 저장만 하며, 장소가 미정이면 둘 다 null
alter table concerts
    add column latitude  decimal(10, 7) null after address,
    add column longitude decimal(10, 7) null after latitude;
