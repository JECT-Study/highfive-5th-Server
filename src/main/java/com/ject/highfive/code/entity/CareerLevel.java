package com.ject.highfive.code.entity;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

// 밴드 연주 기간(수준), 선택지 4개 (결정 #42). 모집 공고 필터(WantedCareerLevel)와 같은 값을 쓰기로 했고,
// 공고에만 있는 ANY(무관)는 없다. 공고 쪽 OVER_5Y 추가는 모집 공고 담당이 맞춘다
@Getter
@RequiredArgsConstructor
public enum CareerLevel {
  UNDER_1Y("1년 미만"),
  Y1_TO_3("1~3년"),
  OVER_3Y("3년 이상"),
  OVER_5Y("5년 이상");

  private final String displayName;
}
