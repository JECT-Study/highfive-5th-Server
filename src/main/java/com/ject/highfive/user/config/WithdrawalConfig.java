package com.ject.highfive.user.config;

import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Configuration;

@Slf4j
@Configuration
@EnableConfigurationProperties(WithdrawalProperties.class)
public class WithdrawalConfig {

  // 임시 설정이 켜진 채 남지 않도록 앱이 뜰 때 로그로 알린다. 출시 전에는 반드시 끈다
  public WithdrawalConfig(WithdrawalProperties properties) {
    if (properties.restrictionDisabled()) {
      log.warn("탈퇴 제한이 꺼져 있습니다 (WITHDRAWAL_RESTRICTION_DISABLED=true). 유저 테스트가 끝나면 끄세요.");
    }
  }
}
