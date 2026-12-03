package com.ject.highfive.feed.dto;

import com.ject.highfive.feed.entity.FeedComment;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record FeedCommentCreateRequest(
    @Schema(description = "댓글 내용", example = "확인했습니다!")
        @NotBlank(message = "댓글 내용은 필수입니다.")
        @Size(max = FeedLimits.COMMENT_BODY_MAX, message = "댓글은 1000자 이하여야 합니다.")
        String body) {

  // 서버가 정하는 값(글, 작성자)은 요청에 없어 인자로 받는다
  public FeedComment toEntity(Long feedId, Long authorUserId) {
    return FeedComment.builder().postId(feedId).authorUserId(authorUserId).body(body).build();
  }
}
