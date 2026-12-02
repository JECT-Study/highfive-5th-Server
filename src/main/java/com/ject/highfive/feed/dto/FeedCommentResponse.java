package com.ject.highfive.feed.dto;

import com.ject.highfive.feed.entity.FeedComment;
import com.ject.highfive.user.entity.User;
import java.time.LocalDateTime;

// 댓글 화면에는 밴드 정보가 들어가지 않아 author에 밴드를 넣지 않는다 (스펙 3.1)
public record FeedCommentResponse(
    Long commentId, String body, Author author, boolean isMine, LocalDateTime createdAt) {

  // 탈퇴하면 닉네임이 null이 된다(User.nickname). 작성 글·댓글은 "탈퇴한 사용자"로 남긴다 (명세 #1276)
  private static final String WITHDRAWN_NICKNAME = "탈퇴한 사용자";

  public record Author(Long userId, String nickname, String profileImageUrl) {}

  public static FeedCommentResponse of(FeedComment comment, User author, Long loginUserId) {
    String nickname = author.getNickname() == null ? WITHDRAWN_NICKNAME : author.getNickname();
    return new FeedCommentResponse(
        comment.getId(),
        comment.getBody(),
        new Author(author.getId(), nickname, author.getProfileImageUrl()),
        comment.getAuthorUserId().equals(loginUserId),
        comment.getCreatedAt());
  }
}
