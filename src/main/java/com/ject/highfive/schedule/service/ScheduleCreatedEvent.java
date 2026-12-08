package com.ject.highfive.schedule.service;

import com.ject.highfive.feed.entity.FeedVisibility;
import java.util.Set;

// 일정이 등록됐다는 이벤트 (#59). 받는 쪽은 커밋된 뒤 처리한다.
// 공개 범위(visibility, bandIds)를 그대로 실어 받는 쪽이 일정을 볼 수 있는 사람에게만 알린다.
// 구독자: SCHEDULE_CREATED 알림(NotificationEventListener)
public record ScheduleCreatedEvent(
    Long concertId,
    Long scheduleId,
    Long authorUserId,
    String title,
    FeedVisibility visibility,
    Set<Long> bandIds) {

  public ScheduleCreatedEvent {
    bandIds = Set.copyOf(bandIds);
  }
}
