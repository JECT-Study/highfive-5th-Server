package com.ject.highfive.code.entity;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

// 밴드 연주 기간(수준), 선택지 3개 (결정 #42, 5년 이상은 철회). 모집 공고 필터(WantedCareerLevel)와 같은 값을 쓰고,
// 공고에만 있는 ANY(무관)는 없다
@Getter
@RequiredArgsConstructor
public enum CareerLevel {
  UNDER_1Y("1년 미만"),
  Y1_TO_3("1~3년"),
  OVER_3Y("3년 이상");

  private final String displayName;
}
