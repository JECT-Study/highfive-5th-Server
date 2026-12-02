package com.ject.highfive.code.entity;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

// 밴드 활동 지역의 시·도 16개 (결정 BE-DEC-94). 행정표준코드 기준으로 광주광역시·전라남도는
// 전남광주통합특별시 하나다 (JECT-275). 시·군·구는 DistrictCodes에서 시·도별로 나눠 둔다
@Getter
@RequiredArgsConstructor
public enum RegionCode {
  SEOUL("서울"),
  BUSAN("부산"),
  DAEGU("대구"),
  INCHEON("인천"),
  DAEJEON("대전"),
  ULSAN("울산"),
  SEJONG("세종"),
  GYEONGGI("경기"),
  GANGWON("강원"),
  CHUNGBUK("충북"),
  CHUNGNAM("충남"),
  JEONBUK("전북"),
  JEONNAM_GWANGJU("전남광주"),
  GYEONGBUK("경북"),
  GYEONGNAM("경남"),
  JEJU("제주");

  private final String displayName;
}
