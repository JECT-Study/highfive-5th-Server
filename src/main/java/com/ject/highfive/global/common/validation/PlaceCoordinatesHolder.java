package com.ject.highfive.global.common.validation;

import java.math.BigDecimal;

// 장소와 그 좌표를 함께 받는 요청 (공연 생성·수정)
public interface PlaceCoordinatesHolder {

  String place();

  BigDecimal latitude();

  BigDecimal longitude();
}
