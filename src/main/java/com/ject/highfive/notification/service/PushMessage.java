package com.ject.highfive.notification.service;

import java.util.Map;

// 기기 하나에 보낼 푸시. data는 앱이 알림을 눌렀을 때 쓰는 값(type·notificationId·targetType·targetId)이고
// FCM 규칙대로 모두 문자열이다. userId는 만료 토큰을 지울 때 쓴다
public record PushMessage(
    Long userId, String token, String title, String body, Map<String, String> data) {}
