package com.ject.highfive.feed.dto;

import com.ject.highfive.feed.entity.FeedComment;

public record FeedCommentCreateResponse(Long commentId) {

  public static FeedCommentCreateResponse from(FeedComment comment) {
    return new FeedCommentCreateResponse(comment.getId());
  }
}
