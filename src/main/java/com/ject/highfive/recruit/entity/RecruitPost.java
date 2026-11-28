package com.ject.highfive.recruit.entity;

import com.ject.highfive.concert.entity.Concert;
import com.ject.highfive.global.common.entity.BaseTimeEntity;
import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Collection;
import java.util.Collections;
import java.util.HashSet;
import java.util.Objects;
import java.util.Set;
import java.util.SortedSet;
import java.util.TreeSet;
import lombok.AccessLevel;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.SortNatural;

@Getter
@Entity
@Table(name = "recruit_posts")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class RecruitPost extends BaseTimeEntity {

  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;

  // 공고를 지운 공연에 다시 쓰면 새 행이 생겨 한 공연에 공고 행이 여럿일 수 있다 (의사결정 D13)
  @ManyToOne(fetch = FetchType.LAZY, optional = false)
  @JoinColumn(name = "concert_id", nullable = false)
  private Concert concert;

  // 살아 있는 공고만 concert_id 값을 갖는다. MySQL에 부분 UNIQUE가 없어 이 컬럼의 UNIQUE로
  // 공연당 살아 있는 공고를 하나로 막는다. 지운 공고는 NULL이라 여럿이어도 걸리지 않는다 (의사결정 D13)
  @Column(name = "active_concert_id", unique = true)
  private Long activeConcertId;

  @Column(name = "author_user_id", nullable = false)
  private Long authorUserId;

  @Enumerated(EnumType.STRING)
  @Column(name = "wanted_career_level", nullable = false, length = 20)
  private WantedCareerLevel wantedCareerLevel;

  // HashSet은 JVM마다 순서가 달라져 화면 순서가 흔들린다. enum 선언 순서로 정렬한다
  @Getter(AccessLevel.NONE)
  @ElementCollection
  @CollectionTable(name = "recruit_post_team_types", joinColumns = @JoinColumn(name = "post_id"))
  @Enumerated(EnumType.STRING)
  @Column(name = "team_type", nullable = false, length = 30)
  @SortNatural
  private SortedSet<TeamType> teamTypes = new TreeSet<>();

  @Column(name = "description", nullable = false, length = 500)
  private String description;

  @Enumerated(EnumType.STRING)
  @Column(name = "status", nullable = false, length = 10)
  private RecruitPostStatus status;

  @Column(name = "deadline", nullable = false)
  private LocalDate deadline;

  @Column(name = "deleted_at")
  private LocalDateTime deletedAt;

  @Builder
  private RecruitPost(
      Concert concert,
      Long authorUserId,
      WantedCareerLevel wantedCareerLevel,
      Collection<TeamType> teamTypes,
      LocalDate deadline,
      String description) {
    this.concert = concert;
    this.activeConcertId = concert.getId();
    this.authorUserId = authorUserId;
    this.wantedCareerLevel = wantedCareerLevel;
    this.deadline = deadline;
    this.description = description;
    this.status = RecruitPostStatus.RECRUITING;
    changeTeamTypes(teamTypes);
  }

  public SortedSet<TeamType> getTeamTypes() {
    return Collections.unmodifiableSortedSet(teamTypes);
  }

  // 마감 판정은 이 메서드 하나에서만 한다 (의사결정 D10). 마감일 당일까지는 모집 중
  public boolean isClosed(LocalDate today) {
    return status == RecruitPostStatus.CLOSED || deadline.isBefore(today);
  }

  // 팀 유형을 먼저 바꿔, 팀 유형이 거부되면 다른 필드도 바뀌지 않게 한다
  public void update(
      WantedCareerLevel wantedCareerLevel,
      Collection<TeamType> teamTypes,
      LocalDate deadline,
      String description) {
    changeTeamTypes(teamTypes);
    this.wantedCareerLevel = wantedCareerLevel;
    this.deadline = deadline;
    this.description = description;
  }

  public void close() {
    this.status = RecruitPostStatus.CLOSED;
  }

  // 시각은 서비스가 Clock으로 정해 넘긴다. 엔티티는 빈(Clock)에 의존하지 않는다
  public void delete(LocalDateTime now) {
    this.deletedAt = now;
    this.activeConcertId = null;
  }

  // 빠진 유형은 행이 지워지고(hard delete, 의사결정 D9) 새 유형은 추가된다
  private void changeTeamTypes(Collection<TeamType> requested) {
    if (requested == null || requested.isEmpty() || requested.stream().anyMatch(Objects::isNull)) {
      throw new IllegalArgumentException("모집 팀 유형은 null 없이 하나 이상이어야 합니다.");
    }
    Set<TeamType> wanted = new HashSet<>(requested);
    teamTypes.retainAll(wanted);
    teamTypes.addAll(wanted);
  }
}
