package com.ject.highfive.feed.dto;

import com.ject.highfive.feed.entity.FeedAttachmentKind;
import com.ject.highfive.feed.entity.FeedLink;
import com.ject.highfive.feed.entity.FeedPost;
import com.ject.highfive.feed.entity.FeedVisibility;
import com.ject.highfive.feed.service.FeedFileUrlResolver;
import java.time.LocalDateTime;
import java.util.List;

public record FeedDetailResponse(
    Long feedId,
    boolean isNotice,
    FeedVisibility visibility,
    String title,
    String body,
    List<FeedImageResponse> images,
    List<FeedAttachmentResponse> attachments,
    List<String> linkUrls,
    FeedAuthorResponse author,
    List<FeedBandResponse> bands,
    long reactionCount,
    boolean isReacted,
    boolean isMine,
    LocalDateTime createdAt,
    LocalDateTime updatedAt) {

  public static FeedDetailResponse of(
      FeedPost post,
      FeedFileUrlResolver urls,
      FeedAuthorResponse author,
      List<FeedBandResponse> bands,
      long reactionCount,
      boolean reacted,
      Long loginUserId) {
    List<FeedImageResponse> images =
        post.getAttachments().stream()
            .filter(a -> a.getKind() == FeedAttachmentKind.IMAGE)
            .map(a -> new FeedImageResponse(a.getFileKey(), urls.resolve(a.getFileKey())))
            .toList();
    List<FeedAttachmentResponse> files =
        post.getAttachments().stream()
            .filter(a -> a.getKind() == FeedAttachmentKind.FILE)
            .map(
                a ->
                    new FeedAttachmentResponse(
                        a.getFileKey(), a.getFileName(), urls.resolve(a.getFileKey()), null))
            .toList();
    // 수정한 적이 없으면 null. 감사 필드가 작성 때 같은 시각으로 채워진다 (스펙 3.4)
    LocalDateTime updatedAt =
        post.getUpdatedAt().equals(post.getCreatedAt()) ? null : post.getUpdatedAt();
    return new FeedDetailResponse(
        post.getId(),
        post.isNotice(),
        post.getVisibility(),
        post.getTitle(),
        post.getBody(),
        images,
        files,
        post.getLinks().stream().map(FeedLink::getUrl).toList(),
        author,
        bands,
        reactionCount,
        reacted,
        post.getAuthorUserId().equals(loginUserId),
        post.getCreatedAt(),
        updatedAt);
  }
}
