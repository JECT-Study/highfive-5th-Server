package com.ject.highfive.schedule.entity;

import com.ject.highfive.feed.entity.FeedVisibility;
import com.ject.highfive.global.common.entity.BaseTimeEntity;
import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.HashSet;
import java.util.Set;
import lombok.AccessLevel;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

// 일정. 보이는 밴드(bandIds)를 함께 들고 있고, 일정을 지우면 함께 지워진다 (D15)
@Getter
@Entity
@Table(name = "schedules")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Schedule extends BaseTimeEntity {

  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;

  @Column(name = "concert_id", nullable = false)
  private Long concertId;

  @Column(name = "author_user_id", nullable = false)
  private Long authorUserId;

  @Column(name = "title", nullable = false, length = 100)
  private String title;

  @Enumerated(EnumType.STRING)
  @Column(name = "kind", nullable = false)
  private ScheduleKind kind;

  @Column(name = "description", length = 200)
  private String description;

  @Column(name = "schedule_date", nullable = false)
  private LocalDate date;

  @Column(name = "start_time")
  private LocalTime startTime;

  @Column(name = "end_time")
  private LocalTime endTime;

  @Column(name = "place", length = 200)
  private String place;

  @Enumerated(EnumType.STRING)
  @Column(name = "visibility", nullable = false)
  private FeedVisibility visibility;

  // 밴드만 바뀌어도 schedules에 UPDATE가 나가게 해 updated_at이 갱신되도록 둔다. API로는 노출하지 않는다
  @Version
  @Column(name = "version", nullable = false)
  private Long version;

  @ElementCollection
  @CollectionTable(name = "schedule_bands", joinColumns = @JoinColumn(name = "schedule_id"))
  @Column(name = "band_id", nullable = false)
  private Set<Long> bandIds = new HashSet<>();

  @Builder
  private Schedule(
      Long concertId,
      Long authorUserId,
      String title,
      ScheduleKind kind,
      LocalDate date,
      LocalTime startTime,
      LocalTime endTime,
      String place,
      String description,
      FeedVisibility visibility,
      Set<Long> bandIds) {
    this.concertId = concertId;
    this.authorUserId = authorUserId;
    this.title = title;
    this.kind = kind;
    this.date = date;
    this.startTime = startTime;
    this.endTime = endTime;
    this.place = place;
    this.description = description;
    this.visibility = visibility;
    this.bandIds.addAll(bandIds);
  }

  // 수정은 전체 교체다. 컬렉션은 새로 대입하지 않고 비운 뒤 채워야 빠진 행이 지워진다
  public void update(
      String title,
      ScheduleKind kind,
      LocalDate date,
      LocalTime startTime,
      LocalTime endTime,
      String place,
      String description,
      FeedVisibility visibility,
      Set<Long> bandIds) {
    this.title = title;
    this.kind = kind;
    this.date = date;
    this.startTime = startTime;
    this.endTime = endTime;
    this.place = place;
    this.description = description;
    this.visibility = visibility;
    this.bandIds.clear();
    this.bandIds.addAll(bandIds);
  }
}
