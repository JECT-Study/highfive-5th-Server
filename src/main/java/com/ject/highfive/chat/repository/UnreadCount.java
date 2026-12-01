package com.ject.highfive.chat.repository;

// 메시지함의 방별 안 읽은 수 (ChatMessageRepository.countUnreadByRoomIds)
public interface UnreadCount {

  Long getRoomId();

  Long getUnreadCount();
}
