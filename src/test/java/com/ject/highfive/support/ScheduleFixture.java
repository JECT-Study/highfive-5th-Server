package com.ject.highfive.support;

import com.ject.highfive.band.entity.Band;
import com.ject.highfive.feed.entity.FeedVisibility;
import com.ject.highfive.schedule.dto.ScheduleWriteRequest;
import com.ject.highfive.schedule.entity.Schedule;
import com.ject.highfive.schedule.entity.ScheduleKind;
import com.ject.highfive.user.entity.User;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.Set;
import org.springframework.test.util.ReflectionTestUtils;

// 일정 테스트가 같이 쓰는 데이터. 종료 시간은 시작 시간 3시간 뒤(시작이 없으면 둘 다 없음)
public final class ScheduleFixture {

  private ScheduleFixture() {}

  public static Schedule schedule(
      Long concertId,
      Long authorUserId,
      LocalDate date,
      LocalTime startTime,
      FeedVisibility visibility,
      Set<Long> bandIds) {
    return Schedule.builder()
        .concertId(concertId)
        .authorUserId(authorUserId)
        .title("1차 합주")
        .kind(ScheduleKind.PRACTICE)
        .date(date)
        .startTime(startTime)
        .endTime(startTime == null ? null : startTime.plusHours(3))
        .place("합정 연습실")
        .description("개인 이펙터 지참")
        .visibility(visibility)
        .bandIds(bandIds)
        .build();
  }

  // 14:00~17:00, 장소·메모 있음
  public static ScheduleWriteRequest request(
      FeedVisibility visibility, List<Long> bandIds, LocalDate date) {
    return new ScheduleWriteRequest(
        "1차 합주",
        ScheduleKind.PRACTICE,
        date,
        visibility,
        bandIds,
        LocalTime.of(14, 0),
        LocalTime.of(17, 0),
        "합정 연습실",
        "개인 이펙터 지참");
  }

  public static User user(Long id, String nickname) {
    User user = User.signUp();
    ReflectionTestUtils.setField(user, "id", id);
    user.updateProfile(nickname, null);
    return user;
  }

  public static Band band(Long id, String name) {
    Band band = BandFixture.band();
    ReflectionTestUtils.setField(band, "id", id);
    ReflectionTestUtils.setField(band, "name", name);
    return band;
  }
}
