package com.ject.highfive.support;

import com.ject.highfive.global.config.ClockConfig;
import java.time.Clock;
import java.time.LocalDate;

// 서비스 단위 테스트의 "오늘". 실행 날짜와 상관없이 오늘 경계(마감일·공연 날짜)를 확인한다
public final class TestClock {

  public static final LocalDate TODAY = LocalDate.of(2026, 1, 10);

  private TestClock() {}

  public static Clock fixed() {
    return Clock.fixed(
        TODAY.atStartOfDay(ClockConfig.SERVER_ZONE).toInstant(), ClockConfig.SERVER_ZONE);
  }
}
