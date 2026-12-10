package com.ject.highfive.band.service;

import java.time.LocalDateTime;

// 대표자가 위임됐다는 이벤트 (#51). 받는 쪽은 커밋된 뒤(@TransactionalEventListener AFTER_COMMIT) 처리한다.
public record BandLeaderDelegatedEvent(
    Long bandId, Long previousLeaderUserId, Long newLeaderUserId, LocalDateTime delegatedAt) {}
