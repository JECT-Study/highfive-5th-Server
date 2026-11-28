package com.ject.highfive.code.entity;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

// 밴드 활동 지역: 시·도 17개 (BE 임시안, 결정 #42 PM 확인 중). 모집 공고 지역 필터도 같은 코드를 쓸 수 있다
@Getter
@RequiredArgsConstructor
public enum RegionCode {
  SEOUL("서울"),
  BUSAN("부산"),
  DAEGU("대구"),
  INCHEON("인천"),
  GWANGJU("광주"),
  DAEJEON("대전"),
  ULSAN("울산"),
  SEJONG("세종"),
  GYEONGGI("경기"),
  GANGWON("강원"),
  CHUNGBUK("충북"),
  CHUNGNAM("충남"),
  JEONBUK("전북"),
  JEONNAM("전남"),
  GYEONGBUK("경북"),
  GYEONGNAM("경남"),
  JEJU("제주");

  private final String displayName;
}
