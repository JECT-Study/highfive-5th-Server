package com.ject.highfive.chat.service;

// 채팅방에서 나갔다는 이벤트 (#22). 문의방은 한쪽 밴드가, 공연 채팅방은 한 사람이 나간다.
// 나간 쪽이 열어 둔 채팅방 구독을 끊는다 (ChatSubscriptionRevoker)
public record ChatRoomLeftEvent(Long roomId) {}
