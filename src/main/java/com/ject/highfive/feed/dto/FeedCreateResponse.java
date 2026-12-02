package com.ject.highfive.feed.dto;

import com.ject.highfive.feed.entity.FeedPost;

public record FeedCreateResponse(Long feedId) {

  public static FeedCreateResponse from(FeedPost feed) {
    return new FeedCreateResponse(feed.getId());
  }
}
