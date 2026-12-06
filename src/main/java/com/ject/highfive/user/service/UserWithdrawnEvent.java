package com.ject.highfive.user.service;

import java.time.LocalDateTime;
import java.util.List;

// 회원이 탈퇴했다는 이벤트. 받는 쪽은 커밋된 뒤(@TransactionalEventListener AFTER_COMMIT) 처리한다.
// 공연·채팅 권한은 소속(ACTIVE)으로 판단하므로 이벤트 없이도 빠진다.
// 예정된 구독자: 채팅 담당의 열린 WebSocket(STOMP) 구독 정리, 푸시 기기 토큰 삭제(푸시 작업)
public record UserWithdrawnEvent(
    Long userId, List<Long> leftBandIds, List<Long> deletedBandIds, LocalDateTime withdrawnAt) {}
