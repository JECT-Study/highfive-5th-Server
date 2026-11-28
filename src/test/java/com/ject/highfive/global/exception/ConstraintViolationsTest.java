package com.ject.highfive.global.exception;

import static org.assertj.core.api.Assertions.assertThat;

import java.sql.SQLException;
import org.hibernate.exception.ConstraintViolationException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;

class ConstraintViolationsTest {

  private static DataIntegrityViolationException reported(String constraintName) {
    return new DataIntegrityViolationException(
        "could not execute statement",
        new ConstraintViolationException(
            "constraint violation", new SQLException("duplicate"), constraintName));
  }

  private static DataIntegrityViolationException messageOnly(String message) {
    return new DataIntegrityViolationException(
        "could not execute statement",
        new ConstraintViolationException("constraint violation", new SQLException(message), null));
  }

  @Test
  @DisplayName("MySQL(테이블 접두사)·H2(스키마 접두사·인덱스 접미사)·대소문자 표기를 같은 제약으로 본다")
  void matchesDbSpecificNames() {
    assertThat(
            ConstraintViolations.isViolationOf(
                reported("uk_bands_active_name"), "uk_bands_active_name"))
        .isTrue();
    assertThat(
            ConstraintViolations.isViolationOf(
                reported("bands.uk_bands_active_name"), "uk_bands_active_name"))
        .isTrue();
    assertThat(
            ConstraintViolations.isViolationOf(
                reported("PUBLIC.UK_BANDS_ACTIVE_NAME_INDEX_4"), "uk_bands_active_name"))
        .isTrue();
  }

  @Test
  @DisplayName("H2 인덱스 번호가 16진수여도 같은 제약으로 보고, 빈 제약 이름은 메시지로 판단한다")
  void handlesHexIndexSuffixAndBlankReportedName() {
    assertThat(
            ConstraintViolations.isViolationOf(
                reported("PUBLIC.UK_BANDS_ACTIVE_NAME_INDEX_1C"), "uk_bands_active_name"))
        .isTrue();
    DataIntegrityViolationException blankName =
        new DataIntegrityViolationException(
            "could not execute statement",
            new ConstraintViolationException(
                "constraint violation",
                new SQLException("Duplicate entry for key 'bands.uk_bands_active_name'"),
                " "));
    assertThat(ConstraintViolations.isViolationOf(blankName, "uk_bands_active_name")).isTrue();
  }

  @Test
  @DisplayName("이름이 앞부분만 겹치는 다른 제약(uk_foo와 uk_foo_bar)은 구분한다")
  void doesNotMatchPrefixOfOtherConstraint() {
    assertThat(ConstraintViolations.isViolationOf(reported("uk_foo_bar"), "uk_foo")).isFalse();
    assertThat(ConstraintViolations.isViolationOf(reported("uk_foo"), "uk_foo_bar")).isFalse();
    assertThat(
            ConstraintViolations.isViolationOf(
                reported("uk_bands_invite_code"), "uk_bands_active_name"))
        .isFalse();
  }

  @Test
  @DisplayName("제약 이름을 알아냈으면 바깥 메시지에 다른 이름이 있어도 그 이름으로만 판단한다")
  void prefersReportedConstraintName() {
    DataIntegrityViolationException e =
        new DataIntegrityViolationException(
            "uk_bands_active_name 관련 메시지",
            new ConstraintViolationException(
                "constraint violation", new SQLException("duplicate"), "uk_bands_invite_code"));

    assertThat(ConstraintViolations.isViolationOf(e, "uk_bands_active_name")).isFalse();
  }

  @Test
  @DisplayName("제약 이름이 없으면 메시지에서 단어 단위로 찾는다")
  void fallsBackToMessage() {
    assertThat(
            ConstraintViolations.isViolationOf(
                messageOnly("Duplicate entry 'Rock' for key 'bands.uk_bands_active_name'"),
                "uk_bands_active_name"))
        .isTrue();
    assertThat(
            ConstraintViolations.isViolationOf(
                messageOnly("Duplicate entry for key 'uk_bands_active_name_old'"),
                "uk_bands_active_name"))
        .isFalse();
  }

  @Test
  @DisplayName("찾을 제약 이름이 비어 있으면 항상 false")
  void blankTargetIsFalse() {
    assertThat(ConstraintViolations.isViolationOf(reported("uk_users_nickname"), "")).isFalse();
    assertThat(ConstraintViolations.isViolationOf(reported("uk_users_nickname"), null)).isFalse();
  }
}
