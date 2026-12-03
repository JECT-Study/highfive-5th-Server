package com.ject.highfive.chat.entity;

// 시스템 메시지 종류. 문구는 클라이언트가 이 값으로 만든다.
// 테이블은 MySQL ENUM이라 값을 추가하면 마이그레이션에서 MODIFY COLUMN도 해야 한다 (V17)
public enum SystemMessageType {
  // 문의 수락 (공고 문의)
  ACCEPTED,
  // 문의 거절 (공고 문의)
  REJECTED,
  // 대표자 변경: subjectBandId 밴드의 대표자가 subjectUserId로 바뀜
  LEADER_CHANGED
}
