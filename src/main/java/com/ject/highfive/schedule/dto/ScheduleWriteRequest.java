package com.ject.highfive.schedule.dto;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.ject.highfive.feed.entity.FeedVisibility;
import com.ject.highfive.schedule.entity.Schedule;
import com.ject.highfive.schedule.entity.ScheduleKind;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.Set;

// API 명세 5.2 등록과 5.4 수정이 같은 본문이다(수정은 전체 교체)
// bandIds는 TEAM일 때만 쓴다. TEAM인데 비어 있는지는 isBandIdsRequiredWhenTeam이, 내 밴드인지는 서비스가 본다
public record ScheduleWriteRequest(
    @Schema(description = "일정 이름", example = "1차 합주")
        @NotBlank(message = "일정 이름은 필수입니다.")
        @Size(max = 100, message = "일정 이름은 100자 이하여야 합니다.")
        String title,
    @Schema(
            description = "유형. PRACTICE 합주 / REHEARSAL 리허설 / MEETING 회의 / ETC 기타",
            example = "PRACTICE")
        @NotNull(message = "유형은 필수입니다.")
        ScheduleKind kind,
    @Schema(description = "날짜", example = "2026-12-05") @NotNull(message = "날짜는 필수입니다.")
        LocalDate date,
    @Schema(description = "공개 범위. ALL: 전체 참여 팀, TEAM: 고른 내 밴드만", example = "TEAM")
        @NotNull(message = "공개 범위는 필수입니다.")
        FeedVisibility visibility,
    @Schema(description = "TEAM일 때 공개할 내 밴드. ALL이면 보내도 무시하고 서버가 내 참여 밴드 전부로 채움", nullable = true)
        List<@NotNull(message = "밴드 ID가 비어 있습니다.") Long> bandIds,
    @Schema(description = "시작 시간", example = "14:00:00", nullable = true) LocalTime startTime,
    @Schema(
            description = "종료 시간. 시작 시간이 있어야 하고 시작보다 빠를 수 없다",
            example = "17:00:00",
            nullable = true)
        LocalTime endTime,
    @Schema(description = "장소", example = "합정 연습실", nullable = true)
        @Size(max = 200, message = "장소는 200자 이하여야 합니다.")
        String place,
    @Schema(description = "메모", example = "개인 이펙터 지참", nullable = true)
        @Size(max = 200, message = "메모는 200자 이하여야 합니다.")
        String description) {

  // 요청 모양 오류라 공연·멤버 확인보다 먼저 COMMON_004 + errors로 돌려준다.
  // 오류의 field는 메서드 이름에서 나와 bandIdsRequiredWhenTeam이다 (피드와 같음)
  @JsonIgnore
  @Schema(hidden = true)
  @AssertTrue(message = "공개할 밴드를 하나 이상 골라 주세요.")
  public boolean isBandIdsRequiredWhenTeam() {
    return visibility != FeedVisibility.TEAM || (bandIds != null && !bandIds.isEmpty());
  }

  // 종료일 필드가 없어 자정을 넘기는 일정은 표현하지 않는다. 시작=종료는 허용
  @JsonIgnore
  @Schema(hidden = true)
  @AssertTrue(message = "종료 시간은 시작 시간 이후여야 합니다.")
  public boolean isTimeRangeValid() {
    return endTime == null || (startTime != null && !endTime.isBefore(startTime));
  }

  // 서버가 정하는 값(공연, 등록자, 확정한 밴드)은 요청에 없어 인자로 받는다
  public Schedule toEntity(Long concertId, Long authorUserId, Set<Long> bandIds) {
    return Schedule.builder()
        .concertId(concertId)
        .authorUserId(authorUserId)
        .title(title)
        .kind(kind)
        .date(date)
        .startTime(startTime)
        .endTime(endTime)
        .place(place)
        .description(description)
        .visibility(visibility)
        .bandIds(bandIds)
        .build();
  }

  // 수정은 전체 교체다. 안 보낸 선택 값(시간·장소·메모)은 지워진다
  public void applyTo(Schedule schedule, Set<Long> bandIds) {
    schedule.update(title, kind, date, startTime, endTime, place, description, visibility, bandIds);
  }
}
