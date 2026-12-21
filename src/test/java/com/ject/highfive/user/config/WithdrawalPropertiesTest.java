package com.ject.highfive.user.config;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.boot.context.properties.source.MapConfigurationPropertySource;

class WithdrawalPropertiesTest {

  private WithdrawalProperties bind(Map<String, String> values) {
    return new Binder(new MapConfigurationPropertySource(values))
        .bindOrCreate("withdrawal", WithdrawalProperties.class);
  }

  @Test
  @DisplayName("값이 없거나 비어 있으면 탈퇴 제한을 유지하고, true일 때만 끈다")
  void defaultsToRestricted() {
    assertThat(bind(Map.of()).restrictionDisabled()).isFalse();
    assertThat(bind(Map.of("withdrawal.restriction-disabled", "")).restrictionDisabled()).isFalse();
    assertThat(bind(Map.of("withdrawal.restriction-disabled", "false")).restrictionDisabled())
        .isFalse();
    assertThat(bind(Map.of("withdrawal.restriction-disabled", "true")).restrictionDisabled())
        .isTrue();
  }
}
