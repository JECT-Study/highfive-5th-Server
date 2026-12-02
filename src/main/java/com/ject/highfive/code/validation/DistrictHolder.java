package com.ject.highfive.code.validation;

import java.util.LinkedHashSet;
import java.util.List;

// 시·도와 시·군·구를 함께 받는 요청 (밴드 생성·수정). @ValidDistricts가 짝을 검사하고,
// 아래 기본 메서드는 검증을 통과한 뒤에만 부른다
public interface DistrictHolder {

  String regionCode();

  List<String> districtCodes();

  // 중복은 처음 나온 순서대로 하나만 남긴다
  default List<String> districts() {
    return List.copyOf(new LinkedHashSet<>(districtCodes()));
  }
}
