package com.ject.highfive.schedule.dto;

import com.ject.highfive.feed.dto.FeedAuthorResponse;
import com.ject.highfive.feed.dto.FeedBandResponse;
import com.ject.highfive.feed.entity.FeedVisibility;
import com.ject.highfive.schedule.entity.Schedule;
import com.ject.highfive.schedule.entity.ScheduleKind;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;

// 월간 조회(5.1)의 일정 항목이자 상세(5.3)의 응답. author는 피드와 같은 표시 규칙(탈퇴한 사용자 가림)을 쓴다
public record ScheduleResponse(
    Long scheduleId,
    String title,
    ScheduleKind kind,
    LocalDate date,
    LocalTime startTime,
    LocalTime endTime,
    String place,
    String description,
    FeedVisibility visibility,
    List<FeedBandResponse> bands,
    FeedAuthorResponse author,
    boolean isMine) {

  public static ScheduleResponse of(
      Schedule schedule,
      FeedAuthorResponse author,
      List<FeedBandResponse> bands,
      Long loginUserId) {
    return new ScheduleResponse(
        schedule.getId(),
        schedule.getTitle(),
        schedule.getKind(),
        schedule.getDate(),
        schedule.getStartTime(),
        schedule.getEndTime(),
        schedule.getPlace(),
        schedule.getDescription(),
        schedule.getVisibility(),
        bands,
        author,
        schedule.getAuthorUserId().equals(loginUserId));
  }
}
