package com.ject.highfive.chat.dto;

// 메시지함 탭. 공연 채팅 탭은 공연 채팅방을 만들 때 추가한다
public enum ChatRoomTab {
  ALL(true, true),
  // 받은 문의: 내 밴드가 공고를 올린 밴드인 방
  RECEIVED(true, false),
  // 보낸 문의: 내 밴드가 문의한 밴드인 방
  SENT(false, true);

  private final boolean includesReceived;
  private final boolean includesSent;

  ChatRoomTab(boolean includesReceived, boolean includesSent) {
    this.includesReceived = includesReceived;
    this.includesSent = includesSent;
  }

  public boolean includesReceived() {
    return includesReceived;
  }

  public boolean includesSent() {
    return includesSent;
  }
}
