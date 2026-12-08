package com.ject.highfive.notification.service;

import com.ject.highfive.notification.entity.NotificationTargetType;
import com.ject.highfive.notification.entity.NotificationType;
import java.util.List;

// 보낼 알림 하나. 받는 사람마다 같은 내용으로 알림 페이지에 1행씩 쌓고 푸시를 보낸다.
// 받는 사람은 부르는 쪽이 정한다(행동한 본인은 빼고 넘긴다). 탈퇴 회원은 발송기가 뺀다
public record NotificationCommand(
    NotificationType type,
    List<Long> receiverUserIds,
    String title,
    String body,
    NotificationTargetType targetType,
    Long targetId) {}
