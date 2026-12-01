package com.ject.highfive.band.service;

import java.time.LocalDateTime;

// 대표자가 팀원을 내보냈다는 이벤트 (#50·#51). 받는 쪽은 커밋된 뒤(@TransactionalEventListener AFTER_COMMIT) 처리한다.
// 공연·채팅 권한은 소속(ACTIVE)으로 판단하므로 이벤트 없이도 빠진다.
// 예정된 구독자: 내보낸 팀원이 계좌 주인이면 주최 대표자로 되돌리기(#44 계좌 주인 기능),
// 채팅 담당: 내보낸 팀원의 이미 열린 WebSocket(STOMP) 구독 정리 검토 (새 구독·REST는 매번 소속을 확인해 막힌다)
public record BandMemberRemovedEvent(
    Long bandId, Long removedUserId, Long removedByUserId, LocalDateTime removedAt) {}
