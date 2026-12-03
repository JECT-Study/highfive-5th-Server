package com.ject.highfive.feed.dto;

import com.ject.highfive.user.entity.User;
import com.ject.highfive.user.entity.UserStatus;

// 댓글·목록·공지·상세가 같이 쓰는 작성자 표시. 탈퇴한 사용자는 지우지 않고 이름 "탈퇴한 사용자", 프로필 사진은
// 기본 이미지(null)로 보인다 (기능명세서 #54). 탈퇴해도 닉네임·이미지가 행에 남을 수 있어 값이 아니라 상태로 가린다
public record FeedAuthorResponse(Long userId, String nickname, String profileImageUrl) {

  private static final String WITHDRAWN_NICKNAME = "탈퇴한 사용자";

  public static FeedAuthorResponse from(User user) {
    boolean withdrawn = user.getStatus() == UserStatus.WITHDRAWN;
    return new FeedAuthorResponse(
        user.getId(),
        withdrawn ? WITHDRAWN_NICKNAME : user.getNickname(),
        withdrawn ? null : user.getProfileImageUrl());
  }
}
