package com.ject.highfive.global.sms;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class SmsPropertiesTest {

  @Test
  @DisplayName("키·시크릿·발신번호가 모두 있어야 실제로 보낸다")
  void enabledOnlyWithAllKeys() {
    assertThat(new SmsProperties("k", "s", "01000000000", null).enabled()).isTrue();
    assertThat(new SmsProperties("k", "s", " ", null).enabled()).isFalse();
    assertThat(new SmsProperties(null, "s", "01000000000", null).enabled()).isFalse();
  }

  @Test
  @DisplayName("발신번호는 숫자만, 주소는 끝의 /를 떼고 쓴다")
  void normalizesValues() {
    SmsProperties properties =
        new SmsProperties("k", "s", "010-0000-0000", "https://api.solapi.com/");

    assertThat(properties.senderDigits()).isEqualTo("01000000000");
    assertThat(properties.baseUrlOrDefault()).isEqualTo("https://api.solapi.com");
    assertThat(new SmsProperties("k", "s", "1", null).baseUrlOrDefault())
        .isEqualTo("https://api.solapi.com");
  }
}
