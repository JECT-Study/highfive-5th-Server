package com.ject.highfive.feed.service;

import com.ject.highfive.feed.entity.FeedVisibility;
import java.util.Set;

// 피드에 공지가 올라왔다는 이벤트 (#59). 받는 쪽은 커밋된 뒤 처리한다.
// 공개 범위(visibility, bandIds)를 그대로 실어 받는 쪽이 글을 볼 수 있는 사람에게만 알린다.
// 구독자: NOTICE_POSTED 알림(NotificationEventListener)
public record FeedNoticePostedEvent(
    Long concertId,
    Long feedId,
    Long authorUserId,
    String title,
    FeedVisibility visibility,
    Set<Long> bandIds) {

  public FeedNoticePostedEvent {
    bandIds = Set.copyOf(bandIds);
  }
}
