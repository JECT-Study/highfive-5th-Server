package com.ject.highfive.feed.dto;

import com.ject.highfive.feed.entity.FeedPost;
import com.ject.highfive.feed.entity.FeedVisibility;
import java.time.LocalDateTime;
import java.util.List;

public record FeedListItemResponse(
    Long feedId,
    boolean isNotice,
    FeedVisibility visibility,
    String title,
    String bodyPreview,
    String thumbnailUrl,
    FeedAuthorResponse author,
    List<FeedBandResponse> bands,
    long commentCount,
    long reactionCount,
    boolean isReacted,
    boolean isMine,
    LocalDateTime createdAt) {

  public static FeedListItemResponse of(
      FeedPost post,
      String thumbnailUrl,
      FeedAuthorResponse author,
      List<FeedBandResponse> bands,
      long commentCount,
      long reactionCount,
      boolean reacted,
      Long loginUserId) {
    return new FeedListItemResponse(
        post.getId(),
        post.isNotice(),
        post.getVisibility(),
        post.getTitle(),
        preview(post.getBody()),
        thumbnailUrl,
        author,
        bands,
        commentCount,
        reactionCount,
        reacted,
        post.getAuthorUserId().equals(loginUserId),
        post.getCreatedAt());
  }

  // 글자 수가 아니라 코드 포인트로 자른다. 이모지가 반으로 잘리지 않게 한다
  private static String preview(String body) {
    int length = body.codePointCount(0, body.length());
    if (length <= FeedLimits.BODY_PREVIEW_MAX) {
      return body;
    }
    return body.substring(0, body.offsetByCodePoints(0, FeedLimits.BODY_PREVIEW_MAX));
  }
}
