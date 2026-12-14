package com.ject.highfive.global.crypto;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class AccountNumberCipherTest {

  // "highfive-test-account-crypto-key" (32바이트)
  private static final String KEY = "aGlnaGZpdmUtdGVzdC1hY2NvdW50LWNyeXB0by1rZXk=";
  // "another-test-account-crypto-key!" (32바이트)
  private static final String OTHER_KEY = "YW5vdGhlci10ZXN0LWFjY291bnQtY3J5cHRvLWtleSE=";

  private final AccountNumberCipher cipher = new AccountNumberCipher(KEY);

  @Test
  @DisplayName("암호화한 값은 원문과 다르고, 풀면 원문이다")
  void roundTrip() {
    String encrypted = cipher.encrypt("110-123-456789");

    assertThat(encrypted).isNotEqualTo("110-123-456789");
    assertThat(cipher.decrypt(encrypted)).isEqualTo("110-123-456789");
  }

  @Test
  @DisplayName("같은 값도 암호화할 때마다 결과가 다르다 (무작위 IV)")
  void differentCiphertextEachTime() {
    assertThat(cipher.encrypt("110-123-456789")).isNotEqualTo(cipher.encrypt("110-123-456789"));
  }

  @Test
  @DisplayName("원문은 암호문으로 보지 않는다 (마이그레이션이 건너뛰지 않게)")
  void plaintextIsNotEncrypted() {
    assertThat(cipher.isEncrypted("110-123-456789")).isFalse();
    assertThat(cipher.isEncrypted("12345678901234")).isFalse();
    assertThat(cipher.isEncrypted(cipher.encrypt("110-123-456789"))).isTrue();
  }

  @Test
  @DisplayName("다른 키로 만든 암호문은 풀지 않고 실패한다")
  void otherKeyFails() {
    String encrypted = new AccountNumberCipher(OTHER_KEY).encrypt("110-123-456789");

    assertThatThrownBy(() -> cipher.decrypt(encrypted)).isInstanceOf(IllegalStateException.class);
  }

  @Test
  @DisplayName("키가 없거나 32바이트가 아니면 시작하지 않는다")
  void rejectsInvalidKey() {
    assertThatThrownBy(() -> new AccountNumberCipher(null))
        .isInstanceOf(IllegalStateException.class);
    assertThatThrownBy(() -> new AccountNumberCipher("")).isInstanceOf(IllegalStateException.class);
    assertThatThrownBy(() -> new AccountNumberCipher("c2hvcnQ=")) // "short"
        .isInstanceOf(IllegalStateException.class);
    assertThatThrownBy(() -> new AccountNumberCipher("Base64가 아님"))
        .isInstanceOf(IllegalStateException.class);
  }
}
