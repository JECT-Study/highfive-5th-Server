package com.ject.highfive.schedule.dto;

import com.ject.highfive.schedule.entity.Schedule;

public record ScheduleCreateResponse(Long scheduleId) {

  public static ScheduleCreateResponse from(Schedule schedule) {
    return new ScheduleCreateResponse(schedule.getId());
  }
}
