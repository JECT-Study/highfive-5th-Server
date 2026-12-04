package com.ject.highfive.schedule.repository;

import com.ject.highfive.schedule.entity.Schedule;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Set;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ScheduleRepository extends JpaRepository<Schedule, Long> {

  interface ScheduleBand {

    Long getScheduleId();

    Long getBandId();
  }

  // 보이는 일정 = 전체 공개이거나 내 밴드가 bandIds에 있는 일정. teamOnly면 내 밴드가 쓴 일정만.
  // 교집합은 exists로 봐서 일정이 여러 밴드를 가져도 행이 중복되지 않는다.
  // 시작 시간이 없는 일정은 그 날의 맨 앞에 둔다
  @Query(
      """
      select s from Schedule s
      where s.concertId = :concertId
        and s.date >= :from and s.date <= :to
        and (
          (:teamOnly = false
            and s.visibility = com.ject.highfive.feed.entity.FeedVisibility.ALL)
          or exists (
            select 1 from Schedule q join q.bandIds b
            where q.id = s.id and b in :myBandIds)
        )
      order by s.date asc, s.startTime asc nulls first, s.id asc
      """)
  List<Schedule> findVisible(
      @Param("concertId") Long concertId,
      @Param("from") LocalDate from,
      @Param("to") LocalDate to,
      @Param("myBandIds") Set<Long> myBandIds,
      @Param("teamOnly") boolean teamOnly);

  @Query(
      "select s.id as scheduleId, b as bandId from Schedule s join s.bandIds b"
          + " where s.id in :scheduleIds")
  List<ScheduleBand> findBandRows(@Param("scheduleIds") Collection<Long> scheduleIds);
}
