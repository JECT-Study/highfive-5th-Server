package com.ject.highfive.notification.service;

import com.ject.highfive.notification.entity.Notification;
import com.ject.highfive.notification.entity.NotificationTargetType;
import com.ject.highfive.notification.entity.NotificationType;
import java.util.List;

// 보낼 알림 하나. 받는 사람마다 같은 내용으로 알림 페이지에 1행씩 쌓고 푸시를 보낸다.
// 받는 사람은 부르는 쪽이 정한다(행동한 본인은 빼고 넘긴다). 탈퇴 회원은 발송기가 뺀다.
// 공연명·글 제목이 길면 저장 칸을 넘으므로 제목·본문을 칸 길이에 맞춰 자른다
public record NotificationCommand(
    NotificationType type,
    List<Long> receiverUserIds,
    String title,
    String body,
    NotificationTargetType targetType,
    Long targetId) {

  private static final String ELLIPSIS = "…";

  public NotificationCommand {
    receiverUserIds = List.copyOf(receiverUserIds);
    title = cut(title, Notification.TITLE_MAX_LENGTH);
    body = cut(body, Notification.BODY_MAX_LENGTH);
  }

  private static String cut(String text, int maxLength) {
    if (text == null || text.length() <= maxLength) {
      return text;
    }
    int end = maxLength - ELLIPSIS.length();
    // 이모지 같은 두 칸짜리 문자를 반으로 자르지 않는다
    if (Character.isHighSurrogate(text.charAt(end - 1))) {
      end--;
    }
    return text.substring(0, end) + ELLIPSIS;
  }
}
