package com.ject.highfive.concert.entity;

import java.util.Collection;
import java.util.List;
import java.util.Objects;

// 선언 순서가 화면 표시 순서다 (ERD 주석 순서와 같게 유지)
public enum Genre {
  ROCK,
  INDIE,
  METAL,
  PUNK,
  POP,
  JAZZ,
  ETC;

  // 요청 검증용. null 목록과 null 원소는 genres 필드 검증이 따로 막으므로 건너뛴다
  public static List<String> namesOf(Collection<Genre> genres) {
    return genres == null
        ? List.of()
        : genres.stream().filter(Objects::nonNull).map(Genre::name).toList();
  }
}
