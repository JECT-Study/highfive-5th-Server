package com.ject.highfive.concert.service;

// 공연이 삭제됐다는 이벤트 (#57). 받는 쪽은 커밋된 뒤 처리한다.
// 삭제된 공연은 조회에서 빠지므로 알림 문구에 쓸 공연명을 함께 싣는다.
// 구독자: CONCERT_DELETED 알림(NotificationEventListener)
public record ConcertDeletedEvent(Long concertId, String title, Long deletedByUserId) {}
