package com.ject.highfive.chat.entity;

// 채팅방 종류. 테이블은 MySQL ENUM이라 값을 추가하면 마이그레이션에서 MODIFY COLUMN도 해야 한다 (V15)
public enum ChatRoomType {
  // 문의방: 공고 문의, 밴드 프로필 문의
  INQUIRY,
  // 공연 채팅방: 공연마다 하나, 참여 팀 대표자 채팅
  CONCERT
}
