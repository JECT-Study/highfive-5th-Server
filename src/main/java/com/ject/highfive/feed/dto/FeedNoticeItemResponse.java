package com.ject.highfive.feed.dto;

import com.ject.highfive.feed.entity.FeedPost;
import com.ject.highfive.feed.entity.FeedVisibility;
import java.time.LocalDateTime;
import java.util.List;

// 공지 카드에는 제목·작성자·작성 시각만 보인다. 본문 미리보기·썸네일·반응 수는 넣지 않는다
public record FeedNoticeItemResponse(
    Long feedId,
    FeedVisibility visibility,
    String title,
    FeedAuthorResponse author,
    List<FeedBandResponse> bands,
    LocalDateTime createdAt) {

  public static FeedNoticeItemResponse of(
      FeedPost post, FeedAuthorResponse author, List<FeedBandResponse> bands) {
    return new FeedNoticeItemResponse(
        post.getId(), post.getVisibility(), post.getTitle(), author, bands, post.getCreatedAt());
  }
}
