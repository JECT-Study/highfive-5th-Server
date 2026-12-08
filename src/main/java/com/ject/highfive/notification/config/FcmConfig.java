package com.ject.highfive.notification.config;

import com.google.auth.oauth2.GoogleCredentials;
import com.google.firebase.FirebaseApp;
import com.google.firebase.FirebaseOptions;
import com.google.firebase.messaging.FirebaseMessaging;
import com.ject.highfive.notification.service.DeviceTokenService;
import com.ject.highfive.notification.service.FcmPushSender;
import com.ject.highfive.notification.service.NoopPushSender;
import com.ject.highfive.notification.service.PushSender;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.util.Base64;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

// 푸시 발송기. fcm.credentials-base64(FCM_CREDENTIALS_BASE64)가 비어 있으면 보내지 않는 발송기를 쓴다.
// 값이 있는데 읽지 못하면 서버가 뜨지 않게 해 잘못 넣은 키를 배포 때 바로 알 수 있게 한다
@Configuration
public class FcmConfig {

  private static final String APP_NAME = "highfive";

  @Bean
  public PushSender pushSender(
      @Value("${fcm.credentials-base64:}") String credentialsBase64,
      DeviceTokenService deviceTokenService) {
    if (credentialsBase64.isBlank()) {
      return new NoopPushSender();
    }
    return new FcmPushSender(
        FirebaseMessaging.getInstance(firebaseApp(credentialsBase64)), deviceTokenService);
  }

  private static FirebaseApp firebaseApp(String credentialsBase64) {
    return FirebaseApp.getApps().stream()
        .filter(app -> app.getName().equals(APP_NAME))
        .findFirst()
        .orElseGet(() -> FirebaseApp.initializeApp(options(credentialsBase64), APP_NAME));
  }

  private static FirebaseOptions options(String credentialsBase64) {
    try {
      // base64 명령 기본 출력처럼 줄바꿈이 섞여도 읽는다
      byte[] json = Base64.getMimeDecoder().decode(credentialsBase64);
      return FirebaseOptions.builder()
          .setCredentials(GoogleCredentials.fromStream(new ByteArrayInputStream(json)))
          .build();
    } catch (IOException | RuntimeException e) {
      // 키 값이 로그에 남지 않게 원인 메시지만 감싼다
      throw new IllegalStateException("FCM_CREDENTIALS_BASE64를 읽지 못했습니다.", e);
    }
  }
}
