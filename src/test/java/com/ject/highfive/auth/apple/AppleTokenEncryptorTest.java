package com.ject.highfive.auth.apple;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.charset.StandardCharsets;
import java.util.Base64;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class AppleTokenEncryptorTest {

  private static final String VALID_KEY =
      Base64.getEncoder()
          .encodeToString("0123456789abcdef0123456789abcdef".getBytes(StandardCharsets.UTF_8));
  private static final String OTHER_KEY =
      Base64.getEncoder()
          .encodeToString("fedcba9876543210fedcba9876543210".getBytes(StandardCharsets.UTF_8));

  private static AppleOauthProperties propertiesWithKey(String key) {
    return new AppleOauthProperties(null, null, null, null, key, null, null);
  }

  @Test
  @DisplayName("AES-256-GCM으로 암호화한 refresh token은 복호화하면 원문으로 돌아오고 매번 다른 암호문이 나온다")
  void encryptAndDecryptRoundTripWithRandomIv() {
    AppleTokenEncryptor encryptor = new AppleTokenEncryptor(propertiesWithKey(VALID_KEY));

    String first = encryptor.encrypt("r1234567890.apple.refresh.token");
    String second = encryptor.encrypt("r1234567890.apple.refresh.token");

    assertThat(encryptor.isEnabled()).isTrue();
    assertThat(first).isNotBlank().isNotEqualTo("r1234567890.apple.refresh.token");
    assertThat(second).isNotEqualTo(first);
    assertThat(encryptor.decrypt(first)).contains("r1234567890.apple.refresh.token");
    assertThat(encryptor.decrypt(second)).contains("r1234567890.apple.refresh.token");
  }

  @Test
  @DisplayName("암호화 키가 비어 있으면 비활성화되고 암·복호화는 안전하게 빈 결과를 돌려준다")
  void blankKeyDisablesEncryptor() {
    AppleTokenEncryptor encryptor = new AppleTokenEncryptor(propertiesWithKey("  "));

    assertThat(encryptor.isEnabled()).isFalse();
    assertThat(encryptor.encrypt("refresh-token")).isNull();
    assertThat(encryptor.decrypt("anything")).isEmpty();
  }

  @Test
  @DisplayName("암호화 키가 잘못된 Base64이거나 32바이트가 아니면 기동 시 예외를 던진다")
  void invalidKeyFailsFast() {
    assertThatThrownBy(() -> new AppleTokenEncryptor(propertiesWithKey("not-base64!!!")))
        .isInstanceOf(IllegalStateException.class);
    String shortKey = Base64.getEncoder().encodeToString(new byte[16]);
    assertThatThrownBy(() -> new AppleTokenEncryptor(propertiesWithKey(shortKey)))
        .isInstanceOf(IllegalStateException.class);
  }

  @Test
  @DisplayName("변조된 암호문·다른 키·짧은 바이트는 예외 대신 빈 값을 돌려준다")
  void tamperedOrWrongKeyReturnsEmpty() {
    AppleTokenEncryptor encryptor = new AppleTokenEncryptor(propertiesWithKey(VALID_KEY));
    AppleTokenEncryptor otherEncryptor = new AppleTokenEncryptor(propertiesWithKey(OTHER_KEY));
    String encrypted = encryptor.encrypt("apple-refresh-token");

    byte[] raw = Base64.getDecoder().decode(encrypted);
    raw[raw.length - 1] ^= 0x01;
    String tampered = Base64.getEncoder().encodeToString(raw);

    assertThat(encryptor.decrypt(tampered)).isEmpty();
    assertThat(otherEncryptor.decrypt(encrypted)).isEmpty();
    assertThat(encryptor.decrypt(Base64.getEncoder().encodeToString(new byte[10]))).isEmpty();
    assertThat(encryptor.decrypt("not-base64!!!")).isEmpty();
  }
}
