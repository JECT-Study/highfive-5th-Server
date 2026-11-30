package com.ject.highfive.support;

import com.ject.highfive.band.entity.Band;
import com.ject.highfive.code.entity.CareerLevel;
import com.ject.highfive.code.entity.RegionCode;
import java.util.concurrent.atomic.AtomicInteger;

// 방 코드는 UNIQUE라 부를 때마다 다른 값을 붙인다. 이름도 구분하기 쉽게 fx 뒤에 번호를 붙인다
public final class BandFixture {

  private static final AtomicInteger SEQUENCE = new AtomicInteger();

  private BandFixture() {}

  public static Band band() {
    return band("fx" + SEQUENCE.incrementAndGet());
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
        .inviteCode(String.format("T%03d", SEQUENCE.incrementAndGet() % 1000))
        .createdByUserId(1L)
        .build();
  }
}
