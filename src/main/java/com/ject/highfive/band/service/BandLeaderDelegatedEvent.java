package com.ject.highfive.band.service;

import java.time.LocalDateTime;

// 대표자가 위임됐다는 이벤트 (#51). 받는 쪽은 커밋된 뒤(@TransactionalEventListener AFTER_COMMIT) 처리한다.
// 구독자(채팅 담당, #20): 새 대표자에게 LEADER_DELEGATED 알림(ChatNotificationListener),
// 채팅방 "대표자 변경" 안내 메시지(ChatLeaderChangedListener),
// 이전 대표자의 문의방 실시간 구독 끊기(ChatSubscriptionRevoker)
public record BandLeaderDelegatedEvent(
    Long bandId, Long previousLeaderUserId, Long newLeaderUserId, LocalDateTime delegatedAt) {}
