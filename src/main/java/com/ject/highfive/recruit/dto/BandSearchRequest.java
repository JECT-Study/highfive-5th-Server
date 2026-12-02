package com.ject.highfive.recruit.dto;

import com.ject.highfive.code.entity.GenreCode;
import com.ject.highfive.recruit.entity.WantedCareerLevel;
import java.util.List;

// 팀 검색(2.6) 조건. 컨트롤러가 쿼리 파라미터로 만든다. 모든 값은 없을 수 있다.
// districts: 밴드 활동 지역의 시·군·구 코드 (결정 BE-DEC-94·BE-DEC-102)
public record BandSearchRequest(
    String keyword,
    String region,
    List<GenreCode> genres,
    List<WantedCareerLevel> careerLevels,
    List<String> districts) {

  // 시·군·구 조건 없이 찾을 때
  public BandSearchRequest(
      String keyword, String region, List<GenreCode> genres, List<WantedCareerLevel> careerLevels) {
    this(keyword, region, genres, careerLevels, null);
  }
}
