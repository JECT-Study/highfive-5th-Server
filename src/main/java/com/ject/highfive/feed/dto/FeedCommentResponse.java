package com.ject.highfive.feed.dto;

import com.ject.highfive.feed.entity.FeedComment;
import com.ject.highfive.user.entity.User;
import com.ject.highfive.user.entity.UserStatus;
import java.time.LocalDateTime;

// 댓글 화면에는 밴드 정보가 들어가지 않아 author에 밴드를 넣지 않는다 (스펙 3.1)
public record FeedCommentResponse(
    Long commentId, String body, Author author, boolean isMine, LocalDateTime createdAt) {

  // 탈퇴한 사용자가 남긴 댓글은 지우지 않고 이름은 "탈퇴한 사용자", 프로필 사진은 기본 이미지(null)로 표시한다
  // (기능명세서 #54). 탈퇴해도 닉네임·이미지가 행에 남을 수 있어 값이 아니라 상태(WITHDRAWN)로 가린다
  private static final String WITHDRAWN_NICKNAME = "탈퇴한 사용자";

  public record Author(Long userId, String nickname, String profileImageUrl) {}

  public static FeedCommentResponse of(FeedComment comment, User author, Long loginUserId) {
    boolean withdrawn = author.getStatus() == UserStatus.WITHDRAWN;
    return new FeedCommentResponse(
        comment.getId(),
        comment.getBody(),
        new Author(
            author.getId(),
            withdrawn ? WITHDRAWN_NICKNAME : author.getNickname(),
            withdrawn ? null : author.getProfileImageUrl()),
        comment.getAuthorUserId().equals(loginUserId),
        comment.getCreatedAt());
  }
}
