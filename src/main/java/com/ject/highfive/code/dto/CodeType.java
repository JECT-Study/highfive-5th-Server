package com.ject.highfive.code.dto;

// 코드 목록 조회에서 요청할 수 있는 코드 종류
public enum CodeType {
  GENRE,
  POSITION,
  REGION,
  // 시·군·구는 region 파라미터의 시·도 것만 준다 (결정 BE-DEC-94)
  DISTRICT,
  CAREER_LEVEL
}
