package com.ject.highfive.support;

import com.ject.highfive.feed.entity.FeedPost;
import com.ject.highfive.feed.entity.FeedVisibility;
import java.util.List;
import java.util.Set;

public final class FeedFixture {

  private FeedFixture() {}

  public static FeedPost feed(
      Long concertId, Long authorUserId, FeedVisibility visibility, Set<Long> bandIds) {
    return FeedPost.builder()
        .concertId(concertId)
        .authorUserId(authorUserId)
        .notice(false)
        .visibility(visibility)
        .title("리허설 장소 공지")
        .body("이번 주 토요일 리허설은 합주실에서 합니다.")
        .bandIds(bandIds)
        .attachments(List.of())
        .links(List.of())
        .build();
  }
}
