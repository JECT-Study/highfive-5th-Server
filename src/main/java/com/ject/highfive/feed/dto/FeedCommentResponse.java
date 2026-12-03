package com.ject.highfive.feed.dto;

import com.ject.highfive.feed.entity.FeedComment;
import com.ject.highfive.user.entity.User;
import java.time.LocalDateTime;

// 댓글 화면에는 밴드 정보가 들어가지 않아 author에 밴드를 넣지 않는다 (230 스펙 3.1)
public record FeedCommentResponse(
    Long commentId,
    String body,
    FeedAuthorResponse author,
    boolean isMine,
    LocalDateTime createdAt) {

  public static FeedCommentResponse of(FeedComment comment, User author, Long loginUserId) {
    return new FeedCommentResponse(
        comment.getId(),
        comment.getBody(),
        FeedAuthorResponse.from(author),
        comment.getAuthorUserId().equals(loginUserId),
        comment.getCreatedAt());
  }
}
