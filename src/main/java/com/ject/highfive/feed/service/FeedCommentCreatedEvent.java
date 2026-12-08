package com.ject.highfive.feed.service;

import com.ject.highfive.feed.entity.FeedVisibility;
import java.util.Set;

// 피드 글에 댓글이 달렸다는 이벤트 (#59). 받는 쪽은 커밋된 뒤 처리한다.
// 구독자: 글 작성자에게 COMMENT_POSTED 알림(NotificationEventListener)
public record FeedCommentCreatedEvent(
    Long concertId,
    Long feedId,
    Long postAuthorUserId,
    Long commenterUserId,
    FeedVisibility visibility,
    Set<Long> bandIds) {

  public FeedCommentCreatedEvent {
    bandIds = Set.copyOf(bandIds);
  }
}
