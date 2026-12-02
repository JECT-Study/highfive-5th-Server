package com.ject.highfive.chat.dto;

// 메시지함 탭
public enum ChatRoomTab {
  ALL(true, true, true),
  // 받은 문의: 내 밴드가 문의를 받은 밴드(공고 밴드·프로필 밴드)인 문의방
  RECEIVED(true, false, false),
  // 보낸 문의: 내 밴드가 문의한 밴드인 문의방
  SENT(false, true, false),
  // 공연 채팅: 내 밴드가 참여 팀인 공연의 채팅방
  CONCERT(false, false, true);

  private final boolean includesReceived;
  private final boolean includesSent;
  private final boolean includesConcert;

  ChatRoomTab(boolean includesReceived, boolean includesSent, boolean includesConcert) {
    this.includesReceived = includesReceived;
    this.includesSent = includesSent;
    this.includesConcert = includesConcert;
  }

  public boolean includesReceived() {
    return includesReceived;
  }

  public boolean includesSent() {
    return includesSent;
  }

  public boolean includesConcert() {
    return includesConcert;
  }
}
