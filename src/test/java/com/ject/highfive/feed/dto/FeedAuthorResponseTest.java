package com.ject.highfive.feed.dto;

import static org.assertj.core.api.Assertions.assertThat;

import com.ject.highfive.user.entity.User;
import com.ject.highfive.user.entity.UserStatus;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

class FeedAuthorResponseTest {

  private User user(Long id, String nickname, String profileImageUrl) {
    User user = User.signUp();
    ReflectionTestUtils.setField(user, "id", id);
    user.updateProfile(nickname, profileImageUrl);
    return user;
  }

  @Test
  @DisplayName("정상 사용자는 id·닉네임·프로필 이미지를 그대로 낸다")
  void activeUser() {
    FeedAuthorResponse author = FeedAuthorResponse.from(user(7L, "기타리스트", "https://img/7"));

    assertThat(author.userId()).isEqualTo(7L);
    assertThat(author.nickname()).isEqualTo("기타리스트");
    assertThat(author.profileImageUrl()).isEqualTo("https://img/7");
  }

  @Test
  @DisplayName("탈퇴한 사용자는 닉네임·이미지가 행에 남아 있어도 '탈퇴한 사용자'와 null로 가린다")
  void withdrawnUser() {
    User user = user(7L, "탈퇴자닉네임", "https://img/withdrawn");
    ReflectionTestUtils.setField(user, "status", UserStatus.WITHDRAWN);

    FeedAuthorResponse author = FeedAuthorResponse.from(user);

    assertThat(author.userId()).isEqualTo(7L);
    assertThat(author.nickname()).isEqualTo("탈퇴한 사용자");
    assertThat(author.profileImageUrl()).isNull();
  }
}
