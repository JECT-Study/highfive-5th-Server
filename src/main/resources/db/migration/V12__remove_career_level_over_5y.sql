-- 연주 기간 3단계로 확정, 5년 이상(OVER_5Y) 철회 (JECT-274, 결정 #42)
-- 이미 OVER_5Y로 저장된 밴드는 가장 가까운 3년 이상(OVER_3Y)으로 옮긴 뒤 enum에서 뺀다

update bands set career_level = 'OVER_3Y' where career_level = 'OVER_5Y';

alter table bands
    modify column career_level enum ('OVER_3Y','UNDER_1Y','Y1_TO_3') not null;
