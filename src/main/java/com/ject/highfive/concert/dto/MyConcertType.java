package com.ject.highfive.concert.dto;

// 내 공연 탭: 진행 중(공연 날짜가 오늘 이후이거나 미정) / 지난 공연(공연 날짜 다음 날 0시부터)
public enum MyConcertType {
  ONGOING,
  PAST
}
