-- 금지어 (JECT-82, 기획서 #60). 채팅, 모집 공고, 피드 게시글·댓글, 밴드 이름·소개에 들어가면 등록을 막는다.
-- 확실한 욕설, 성적인 표현, 불법적인 단어 위주로 운영자가 DB에 직접 추가·삭제한다.
--   insert into banned_words (word) values ('금지어');
--   delete from banned_words where word = '금지어';
-- 대소문자와 공백을 무시하고 비교한다. created_at은 직접 넣지 않아도 된다
create table banned_words (
                              id         bigint      not null auto_increment,
                              word       varchar(50) not null,
                              created_at datetime(6) not null default current_timestamp(6),
                              primary key (id),
                              constraint uk_banned_words_word unique (word)
) engine=InnoDB default charset=utf8mb4 collate=utf8mb4_unicode_ci;
