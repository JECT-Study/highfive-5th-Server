package com.ject.highfive.schedule.dto;

import com.ject.highfive.concert.entity.Concert;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;

// performDate·startTime은 캘린더에 공연 날짜를 표시하려는 공연 값이다(일정 항목의 startTime과 다름). 미정이면 null
public record ScheduleMonthResponse(
    LocalDate performDate, LocalTime startTime, List<ScheduleResponse> schedules) {

  public static ScheduleMonthResponse of(Concert concert, List<ScheduleResponse> schedules) {
    return new ScheduleMonthResponse(concert.getPerformDate(), concert.getStartTime(), schedules);
  }
}
