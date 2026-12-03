-- 대표자 변경 안내 메시지 (JECT-82, 기획서 #20): "대표자가 OO님으로 변경되었습니다"
-- 밴드의 대표자 위임 이벤트를 받아, 그 밴드가 참여한 채팅방마다 시스템 메시지를 남긴다

-- 시스템 메시지 종류에 LEADER_CHANGED 추가. MySQL ENUM이라 MODIFY가 필요하다
alter table chat_messages
    modify column system_type enum ('ACCEPTED','LEADER_CHANGED','REJECTED');

-- 시스템 메시지의 대상. 보낸 사람(sender_*)과 뜻을 섞지 않으려고 따로 둔다.
-- LEADER_CHANGED: 대표자가 바뀐 밴드와 새 대표자. 기존 sender_*처럼 FK 없이 id만 둔다(탈퇴·삭제 뒤에도 기록은 남는다)
alter table chat_messages
    add column subject_user_id bigint after sender_band_id;

alter table chat_messages
    add column subject_band_id bigint after subject_user_id;
