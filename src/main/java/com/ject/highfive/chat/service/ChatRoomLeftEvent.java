package com.ject.highfive.chat.service;

// 문의방에서 한쪽이 나갔다는 이벤트 (#22). 나간 쪽이 열어 둔 채팅방 구독을 끊는다 (ChatSubscriptionRevoker)
public record ChatRoomLeftEvent(Long roomId) {}
