package com.ject.highfive.support;

import com.ject.highfive.band.entity.Band;
import com.ject.highfive.code.entity.CareerLevel;
import com.ject.highfive.code.entity.RegionCode;
import java.util.Locale;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.atomic.AtomicInteger;

// 방 코드는 UNIQUE라 부를 때마다 다른 값을 붙인다.
// 로컬 컨테이너 재사용(withReuse) 환경에서도 실행 간 충돌이 나지 않도록 방 코드 시작 오프셋을 무작위로 잡는다
public final class BandFixture {

  private static final int INVITE_CODE_SPACE = 36 * 36 * 36 * 36;
  private static final AtomicInteger NAME_SEQUENCE = new AtomicInteger();
  private static final AtomicInteger CODE_SEQUENCE =
      new AtomicInteger(ThreadLocalRandom.current().nextInt(INVITE_CODE_SPACE));

  private BandFixture() {}

  public static Band band() {
    return band("fx" + NAME_SEQUENCE.incrementAndGet());
  }

  public static Band band(String name) {
    return band(name, RegionCode.SEOUL, CareerLevel.Y1_TO_3);
  }

  public static Band band(String name, RegionCode regionCode, CareerLevel careerLevel) {
    return Band.builder()
        .name(name)
        .careerLevel(careerLevel)
        .declaredMemberCount(4)
        .regionCode(regionCode)
        .introduction("소개")
        .inviteCode(nextInviteCode())
        .createdByUserId(1L)
        .build();
  }

  private static String nextInviteCode() {
    int value = Math.floorMod(CODE_SEQUENCE.incrementAndGet(), INVITE_CODE_SPACE);
    String base36 = Integer.toString(value, 36).toUpperCase(Locale.ROOT);
    return "0".repeat(4 - base36.length()) + base36;
  }
}
