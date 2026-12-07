package com.ject.highfive.code.validation;

import java.util.List;

// 장르 코드와 기타(ETC)의 직접 입력 값을 함께 받는 요청 (공연 생성·수정)
public interface GenreCustomNameHolder {

  List<String> genreCodes();

  String genreCustomName();

  // 검증을 통과한 뒤에만 부른다. ETC를 고르지 않았으면 null
  default String trimmedGenreCustomName() {
    return genreCodes().contains("ETC") ? genreCustomName().trim() : null;
  }
}
