package com.ject.highfive.code.validation;

import static org.assertj.core.api.Assertions.assertThat;

import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class GenreCustomNameValidatorTest {

  @ValidGenreCustomName
  record Sample(List<String> genreCodes, String genreCustomName) implements GenreCustomNameHolder {}

  private final Validator validator = Validation.buildDefaultValidatorFactory().getValidator();

  private Set<ConstraintViolation<Sample>> validate(List<String> codes, String name) {
    return validator.validate(new Sample(codes, name));
  }

  private List<String> fields(Set<ConstraintViolation<Sample>> violations) {
    return violations.stream().map(v -> v.getPropertyPath().toString()).toList();
  }

  @Test
  @DisplayName("ETC와 1~10자 한글·영문·숫자 값은 통과하고, 앞뒤 공백은 저장 전에 뺀다")
  void validValue() {
    assertThat(validate(List.of("ROCK", "ETC"), " 시티팝 ")).isEmpty();
    assertThat(new Sample(List.of("ETC"), " 시티팝 ").trimmedGenreCustomName()).isEqualTo("시티팝");
    assertThat(validate(List.of("ETC"), "가".repeat(10))).isEmpty();
  }

  @Test
  @DisplayName("ETC인데 값이 없거나 공백만이면 genreCustomName 오류")
  void etcWithoutValue() {
    assertThat(fields(validate(List.of("ETC"), null))).containsExactly("genreCustomName");
    assertThat(fields(validate(List.of("ETC"), "  "))).containsExactly("genreCustomName");
  }

  @Test
  @DisplayName("11자, 특수문자, 중간 공백은 genreCustomName 오류")
  void invalidFormat() {
    assertThat(fields(validate(List.of("ETC"), "가".repeat(11)))).containsExactly("genreCustomName");
    assertThat(fields(validate(List.of("ETC"), "시티!팝"))).containsExactly("genreCustomName");
    assertThat(fields(validate(List.of("ETC"), "시티 팝"))).containsExactly("genreCustomName");
  }

  @Test
  @DisplayName("ETC가 없는데 값이 있으면 오류, 빈 값·공백만은 보내지 않은 것으로 본다")
  void valueWithoutEtc() {
    assertThat(fields(validate(List.of("ROCK"), "시티팝"))).containsExactly("genreCustomName");
    assertThat(validate(List.of("ROCK"), null)).isEmpty();
    assertThat(validate(List.of("ROCK"), "")).isEmpty();
    assertThat(validate(List.of("ROCK"), "   ")).isEmpty();
    assertThat(new Sample(List.of("ROCK"), "").trimmedGenreCustomName()).isNull();
  }

  @Test
  @DisplayName("장르 목록이 비어 있어도 NPE 없이 값만 검사한다")
  void emptyGenresDoNotThrow() {
    assertThat(validate(List.of(), null)).isEmpty();
    assertThat(fields(validate(List.of(), "시티팝"))).containsExactly("genreCustomName");
  }
}
