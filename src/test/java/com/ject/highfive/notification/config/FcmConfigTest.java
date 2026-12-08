package com.ject.highfive.notification.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;

import com.google.firebase.FirebaseApp;
import com.ject.highfive.notification.service.DeviceTokenService;
import com.ject.highfive.notification.service.FcmPushSender;
import com.ject.highfive.notification.service.NoopPushSender;
import java.nio.charset.StandardCharsets;
import java.security.KeyPairGenerator;
import java.util.Base64;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

// 실제 서비스 계정 키 형식(임시로 만든 RSA 키)으로 Firebase 초기화까지 거쳐 본다.
// 키가 없는 테스트 환경에서는 NoopPushSender만 만들어져 FCM 의존성 누락을 잡지 못한다
class FcmConfigTest {

  private final FcmConfig fcmConfig = new FcmConfig();
  private final DeviceTokenService deviceTokenService = mock(DeviceTokenService.class);

  @AfterEach
  void deleteFirebaseApp() {
    FirebaseApp.getApps().forEach(FirebaseApp::delete);
  }

  private static String serviceAccountJson() throws Exception {
    KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
    generator.initialize(2048);
    String key =
        Base64.getEncoder().encodeToString(generator.generateKeyPair().getPrivate().getEncoded());
    return "{"
        + "\"type\":\"service_account\","
        + "\"project_id\":\"highfive-test\","
        + "\"private_key_id\":\"test-key-id\","
        + "\"private_key\":\"-----BEGIN PRIVATE KEY-----\\n"
        + key
        + "\\n-----END PRIVATE KEY-----\\n\","
        + "\"client_email\":\"push@highfive-test.iam.gserviceaccount.com\","
        + "\"client_id\":\"1\","
        + "\"token_uri\":\"https://oauth2.googleapis.com/token\""
        + "}";
  }

  private static String base64(String json) {
    return Base64.getEncoder().encodeToString(json.getBytes(StandardCharsets.UTF_8));
  }

  @Test
  @DisplayName("키가 비어 있으면 보내지 않는 발송기를 쓴다")
  void blankKeyUsesNoop() {
    assertThat(fcmConfig.pushSender("", deviceTokenService)).isInstanceOf(NoopPushSender.class);
    assertThat(fcmConfig.pushSender("  ", deviceTokenService)).isInstanceOf(NoopPushSender.class);
  }

  @Test
  @DisplayName("올바른 서비스 계정 키면 FCM 발송기를 만들고, 다시 만들어도 같은 Firebase 앱을 쓴다")
  void validKeyUsesFcm() throws Exception {
    String key = base64(serviceAccountJson());

    assertThat(fcmConfig.pushSender(key, deviceTokenService)).isInstanceOf(FcmPushSender.class);
    assertThat(fcmConfig.pushSender(key, deviceTokenService)).isInstanceOf(FcmPushSender.class);
    assertThat(FirebaseApp.getApps()).hasSize(1);
  }

  @Test
  @DisplayName("base64 명령 기본 출력처럼 76자마다 줄이 바뀐 값도 읽는다")
  void acceptsLineWrappedBase64() throws Exception {
    String wrapped =
        Base64.getMimeEncoder()
            .encodeToString(serviceAccountJson().getBytes(StandardCharsets.UTF_8));
    assertThat(wrapped).contains("\r\n");

    assertThat(fcmConfig.pushSender(wrapped + "\n", deviceTokenService))
        .isInstanceOf(FcmPushSender.class);
  }

  @Test
  @DisplayName("키를 읽지 못하면 서버가 뜨지 않게 예외를 던진다")
  void invalidKeyFailsFast() {
    assertThatThrownBy(() -> fcmConfig.pushSender("not-base64!", deviceTokenService))
        .isInstanceOf(IllegalStateException.class);
    assertThatThrownBy(() -> fcmConfig.pushSender(base64("{\"type\":1}"), deviceTokenService))
        .isInstanceOf(IllegalStateException.class);
  }
}
