package com.ject.highfive.schedule.dto;

import static org.assertj.core.api.Assertions.assertThat;

import com.ject.highfive.feed.entity.FeedVisibility;
import com.ject.highfive.schedule.entity.ScheduleKind;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class ScheduleWriteRequestTest {

  private static final Validator VALIDATOR =
      Validation.buildDefaultValidatorFactory().getValidator();
  private static final LocalDate DATE = LocalDate.of(2026, 12, 5);

  private static ScheduleWriteRequest request(
      FeedVisibility visibility, List<Long> bandIds, LocalTime start, LocalTime end) {
    return new ScheduleWriteRequest(
        "1차 합주", ScheduleKind.PRACTICE, DATE, visibility, bandIds, start, end, null, null);
  }

  private static Set<String> invalidFields(ScheduleWriteRequest request) {
    return VALIDATOR.validate(request).stream()
        .map(ConstraintViolation::getPropertyPath)
        .map(Object::toString)
        .collect(Collectors.toSet());
  }

  @Test
  @DisplayName("시간이 둘 다 없거나, 시작만 있거나, 시작=종료이면 통과한다")
  void validTimeCombinations() {
    assertThat(invalidFields(request(FeedVisibility.ALL, null, null, null))).isEmpty();
    assertThat(invalidFields(request(FeedVisibility.ALL, null, LocalTime.of(14, 0), null)))
        .isEmpty();
    assertThat(
            invalidFields(
                request(FeedVisibility.ALL, null, LocalTime.of(14, 0), LocalTime.of(14, 0))))
        .isEmpty();
    assertThat(
            invalidFields(
                request(FeedVisibility.ALL, null, LocalTime.of(14, 0), LocalTime.of(17, 0))))
        .isEmpty();
  }

  @Test
  @DisplayName("종료만 있으면 timeRangeValid 오류다")
  void endWithoutStart() {
    assertThat(invalidFields(request(FeedVisibility.ALL, null, null, LocalTime.of(17, 0))))
        .containsExactly("timeRangeValid");
  }

  @Test
  @DisplayName("종료가 시작보다 빠르면 timeRangeValid 오류다")
  void endBeforeStart() {
    assertThat(
            invalidFields(
                request(FeedVisibility.ALL, null, LocalTime.of(17, 0), LocalTime.of(14, 0))))
        .containsExactly("timeRangeValid");
  }

  @Test
  @DisplayName("TEAM인데 bandIds가 없거나 비어 있으면 bandIdsRequiredWhenTeam 오류, ALL이면 없어도 통과")
  void teamRequiresBandIds() {
    assertThat(invalidFields(request(FeedVisibility.TEAM, null, null, null)))
        .containsExactly("bandIdsRequiredWhenTeam");
    assertThat(invalidFields(request(FeedVisibility.TEAM, List.of(), null, null)))
        .containsExactly("bandIdsRequiredWhenTeam");
    assertThat(invalidFields(request(FeedVisibility.TEAM, List.of(3L), null, null))).isEmpty();
    assertThat(invalidFields(request(FeedVisibility.ALL, null, null, null))).isEmpty();
  }

  @Test
  @DisplayName("제목 100자·장소 200자·메모 200자까지 통과하고 넘으면 오류다")
  void lengthLimits() {
    ScheduleWriteRequest ok =
        new ScheduleWriteRequest(
            "가".repeat(100),
            ScheduleKind.ETC,
            DATE,
            FeedVisibility.ALL,
            null,
            null,
            null,
            "나".repeat(200),
            "다".repeat(200));
    ScheduleWriteRequest tooLong =
        new ScheduleWriteRequest(
            "가".repeat(101),
            ScheduleKind.ETC,
            DATE,
            FeedVisibility.ALL,
            null,
            null,
            null,
            "나".repeat(201),
            "다".repeat(201));

    assertThat(invalidFields(ok)).isEmpty();
    assertThat(invalidFields(tooLong)).containsExactlyInAnyOrder("title", "place", "description");
  }

  @Test
  @DisplayName("제목이 공백이거나 kind·date·visibility가 없으면 각각 오류다")
  void requiredFields() {
    ScheduleWriteRequest empty =
        new ScheduleWriteRequest(" ", null, null, null, null, null, null, null, null);

    assertThat(invalidFields(empty))
        .containsExactlyInAnyOrder("title", "kind", "date", "visibility");
  }

  @Test
  @DisplayName("toEntity는 요청 값과 서버가 정한 공연·작성자·밴드로 일정을 만들고, applyTo는 전부 교체한다")
  void toEntityAndApplyTo() {
    ScheduleWriteRequest request =
        new ScheduleWriteRequest(
            "1차 합주",
            ScheduleKind.PRACTICE,
            DATE,
            FeedVisibility.TEAM,
            List.of(99L),
            LocalTime.of(14, 0),
            LocalTime.of(17, 0),
            "합정 연습실",
            "개인 이펙터 지참");

    var schedule = request.toEntity(12L, 7L, Set.of(3L));

    assertThat(schedule.getConcertId()).isEqualTo(12L);
    assertThat(schedule.getAuthorUserId()).isEqualTo(7L);
    assertThat(schedule.getBandIds()).containsExactly(3L);
    assertThat(schedule.getTitle()).isEqualTo("1차 합주");
    assertThat(schedule.getStartTime()).isEqualTo(LocalTime.of(14, 0));

    new ScheduleWriteRequest(
            "리허설",
            ScheduleKind.REHEARSAL,
            DATE.plusDays(1),
            FeedVisibility.ALL,
            null,
            null,
            null,
            null,
            null)
        .applyTo(schedule, Set.of(3L, 4L));

    assertThat(schedule.getTitle()).isEqualTo("리허설");
    assertThat(schedule.getKind()).isEqualTo(ScheduleKind.REHEARSAL);
    assertThat(schedule.getDate()).isEqualTo(DATE.plusDays(1));
    assertThat(schedule.getStartTime()).isNull();
    assertThat(schedule.getPlace()).isNull();
    assertThat(schedule.getBandIds()).containsExactlyInAnyOrder(3L, 4L);
  }
}
