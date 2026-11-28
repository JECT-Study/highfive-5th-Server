package com.ject.highfive.code.validation;

import com.ject.highfive.code.entity.GenreCode;
import com.ject.highfive.code.entity.PositionCode;
import java.util.LinkedHashSet;
import java.util.List;

// 장르·포지션 코드와 기타(ETC)·직접입력(CUSTOM) 값을 함께 받는 요청 (개인 프로필 저장·밴드 생성).
// @ValidCustomNames가 짝을 검사하고, 아래 기본 메서드는 검증을 통과한 뒤에만 부른다
public interface CustomNameHolder {

  List<String> genreCodes();

  List<String> positionCodes();

  String genreCustomName();

  String positionCustomName();

  // 중복은 처음 나온 순서대로 하나만 남긴다
  default List<GenreCode> genres() {
    return new LinkedHashSet<>(genreCodes()).stream().map(GenreCode::valueOf).toList();
  }

  default List<PositionCode> positions() {
    return new LinkedHashSet<>(positionCodes()).stream().map(PositionCode::valueOf).toList();
  }

  // 직접 입력 값은 앞뒤 공백을 빼고, 해당 코드를 고르지 않았으면 null
  default String trimmedGenreCustomName() {
    return genres().contains(GenreCode.ETC) ? genreCustomName().trim() : null;
  }

  default String trimmedPositionCustomName() {
    return positions().contains(PositionCode.CUSTOM) ? positionCustomName().trim() : null;
  }
}
