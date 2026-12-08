package com.ject.highfive.notification.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.ject.highfive.notification.entity.Notification;
import com.ject.highfive.notification.entity.NotificationTargetType;
import com.ject.highfive.notification.entity.NotificationType;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class NotificationCommandTest {

  private static NotificationCommand command(String title, String body) {
    return new NotificationCommand(
        NotificationType.NOTICE_POSTED,
        List.of(1L),
        title,
        body,
        NotificationTargetType.CONCERT,
        1L);
  }

  @Test
  @DisplayName("제목·본문이 저장 칸보다 길면 칸 길이에 맞춰 자르고 말줄임표를 붙인다")
  void cutsLongText() {
    NotificationCommand command = command("가".repeat(120) + " 새 공지가 올라왔어요", "나".repeat(400));

    assertThat(command.title()).hasSize(Notification.TITLE_MAX_LENGTH).endsWith("…");
    assertThat(command.body()).hasSize(Notification.BODY_MAX_LENGTH).endsWith("…");
  }

  @Test
  @DisplayName("칸 안에 들어가는 제목과 빈 본문은 그대로 둔다")
  void keepsShortText() {
    NotificationCommand command = command("겨울 합동공연 새 공지가 올라왔어요", null);

    assertThat(command.title()).isEqualTo("겨울 합동공연 새 공지가 올라왔어요");
    assertThat(command.body()).isNull();
  }

  @Test
  @DisplayName("자르는 자리에 이모지가 걸리면 반쪽 문자를 남기지 않는다")
  void doesNotSplitEmoji() {
    String title = "가".repeat(Notification.TITLE_MAX_LENGTH - 2) + "🎸" + "나".repeat(10);

    NotificationCommand command = command(title, null);

    assertThat(command.title()).isEqualTo("가".repeat(Notification.TITLE_MAX_LENGTH - 2) + "…");
  }
}
