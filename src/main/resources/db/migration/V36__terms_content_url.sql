-- 약관 전문 공개 페이지(Notion) 주소를 현재 버전(2.0) 약관에 채운다.
-- 앱은 약관 목록 API의 contentUrl을 웹뷰로 연다. 약관이 개정되면 같은 페이지 내용을 고치고 버전 행만 추가한다.
-- 만 18세 이상 확인(AGE_OVER_18)은 체크 항목이라 전문이 없다(null 유지)
update terms
set content_url = 'https://same-drill-1b1.notion.site/42d163d756708071bbbef90d1a10cf39'
where code = 'SERVICE' and version = '2.0';

update terms
set content_url = 'https://fierce-appendix-ef7.notion.site/4318eb158ab880499cb6d9971d3cd412'
where code = 'PRIVACY' and version = '2.0';
