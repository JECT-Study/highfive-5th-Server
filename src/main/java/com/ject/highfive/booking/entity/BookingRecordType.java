package com.ject.highfive.booking.entity;

import java.time.LocalDate;
import lombok.Getter;
import lombok.RequiredArgsConstructor;

// 보관 기록 종류와 보관 기간 (약관 제37조). 기간은 공연 날짜부터 센다
@Getter
@RequiredArgsConstructor
public enum BookingRecordType {
  // 계약·청약철회, 대금결제·재화 공급에 관한 기록
  CONTRACT_PAYMENT(5),
  // 소비자의 불만 또는 분쟁 처리에 관한 기록
  DISPUTE(3);

  private final int retentionYears;

  public LocalDate retainUntil(LocalDate performDate) {
    return performDate.plusYears(retentionYears);
  }
}
