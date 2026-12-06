-- 밴드 "팀원 수" 입력을 없앤다 (JECT-286).
-- 팀원 수는 생성·수정 때 입력받지 않고, 지금 합류한(ACTIVE) 팀원을 세어 보여 준다.
ALTER TABLE bands DROP COLUMN declared_member_count;
