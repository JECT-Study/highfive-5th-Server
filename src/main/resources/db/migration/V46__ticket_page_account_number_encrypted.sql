-- 계좌번호를 AES-256-GCM 암호문(Base64)으로 저장한다. 30자 원문이 약 80자가 되므로 넉넉히 늘린다
alter table ticket_pages modify account_number varchar(255) not null;
