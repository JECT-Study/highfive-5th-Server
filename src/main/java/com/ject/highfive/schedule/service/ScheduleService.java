package com.ject.highfive.schedule.service;

import com.ject.highfive.band.entity.Band;
import com.ject.highfive.band.repository.BandRepository;
import com.ject.highfive.concert.entity.Concert;
import com.ject.highfive.concert.exception.ConcertErrorCode;
import com.ject.highfive.concert.repository.ConcertRepository;
import com.ject.highfive.concert.service.ConcertPermissionChecker;
import com.ject.highfive.feed.dto.FeedAuthorResponse;
import com.ject.highfive.feed.dto.FeedBandResponse;
import com.ject.highfive.feed.entity.FeedScope;
import com.ject.highfive.feed.entity.FeedVisibility;
import com.ject.highfive.global.exception.AuthErrorCode;
import com.ject.highfive.global.exception.BusinessException;
import com.ject.highfive.schedule.dto.ScheduleCreateResponse;
import com.ject.highfive.schedule.dto.ScheduleMonthResponse;
import com.ject.highfive.schedule.dto.ScheduleResponse;
import com.ject.highfive.schedule.dto.ScheduleWriteRequest;
import com.ject.highfive.schedule.entity.Schedule;
import com.ject.highfive.schedule.repository.ScheduleRepository;
import com.ject.highfive.user.entity.User;
import com.ject.highfive.user.repository.UserRepository;
import java.time.Clock;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

// 등록 검사 순서: 공연 존재(404) → 참여 팀 멤버(403) → 끝난 공연(409) → 날짜가 오늘 이전(400) → 밴드 확정(403)
// 수정 검사 순서: 일정 존재(404) → 공연 존재(404) → 등록자(403) → 참여 팀 멤버(403) → 끝난 공연(409) → 밴드 확정(403). 날짜는 보지 않는다
// 삭제 검사 순서: 일정 존재(404) → 공연 존재(404) → 등록자(403). 팀을 나간 등록자도 자기 일정은 지울 수 있다
// 같은 등록자가 두 기기에서 동시에 수정·삭제하면 오류가 날 수 있지만 락은 쓰지 않는다 (스펙 3.9)
@Service
@Transactional
@RequiredArgsConstructor
public class ScheduleService {

  private final ScheduleRepository scheduleRepository;
  private final ConcertRepository concertRepository;
  private final ConcertPermissionChecker concertPermissionChecker;
  private final UserRepository userRepository;
  private final BandRepository bandRepository;
  private final Clock clock;
  private final ApplicationEventPublisher eventPublisher;

  public ScheduleCreateResponse create(Long concertId, Long userId, ScheduleWriteRequest request) {
    Concert concert = findConcert(concertId);
    Set<Long> myBandIds = concertPermissionChecker.checkParticipant(concertId, userId);
    concert.checkNotEnded(LocalDate.now(clock));
    if (request.date().isBefore(LocalDate.now(clock))) {
      throw new BusinessException(ConcertErrorCode.SCHEDULE_DATE_BEFORE_TODAY);
    }
    Set<Long> bandIds = resolveBandIds(request, myBandIds);
    Schedule schedule = scheduleRepository.save(request.toEntity(concertId, userId, bandIds));
    eventPublisher.publishEvent(
        new ScheduleCreatedEvent(
            concertId,
            schedule.getId(),
            userId,
            schedule.getTitle(),
            schedule.getVisibility(),
            schedule.getBandIds()));
    return ScheduleCreateResponse.from(schedule);
  }

  public void update(Long scheduleId, Long userId, ScheduleWriteRequest request) {
    Schedule schedule = findSchedule(scheduleId);
    Concert concert = findConcert(schedule.getConcertId());
    checkAuthor(schedule, userId);
    Set<Long> myBandIds =
        concertPermissionChecker.checkParticipant(schedule.getConcertId(), userId);
    concert.checkNotEnded(LocalDate.now(clock));
    request.applyTo(schedule, resolveBandIds(request, myBandIds));
  }

  public void delete(Long scheduleId, Long userId) {
    Schedule schedule = findSchedule(scheduleId);
    findConcert(schedule.getConcertId());
    checkAuthor(schedule, userId);
    scheduleRepository.delete(schedule);
  }

  // 월 단위라 페이징이 없다. 일정에 딸린 값은 일정 id 목록으로 한 번씩 읽는다 (N+1 방지)
  @Transactional(readOnly = true)
  public ScheduleMonthResponse month(
      Long concertId, Long userId, YearMonth yearMonth, FeedScope scope) {
    Concert concert = findConcert(concertId);
    Set<Long> myBandIds = concertPermissionChecker.checkParticipant(concertId, userId);
    List<Schedule> schedules =
        scheduleRepository.findVisible(
            concertId,
            yearMonth.atDay(1),
            yearMonth.atEndOfMonth(),
            myBandIds,
            scope == FeedScope.TEAM);
    if (schedules.isEmpty()) {
      return ScheduleMonthResponse.of(concert, List.of());
    }
    Map<Long, FeedAuthorResponse> authors = authors(schedules);
    Map<Long, List<FeedBandResponse>> bands =
        bandsBySchedule(schedules.stream().map(Schedule::getId).toList());
    return ScheduleMonthResponse.of(
        concert,
        schedules.stream()
            .map(
                s ->
                    ScheduleResponse.of(
                        s,
                        authors.get(s.getAuthorUserId()),
                        bands.getOrDefault(s.getId(), List.of()),
                        userId))
            .toList());
  }

  // 일정 존재(404) → 공연 존재(404) → 참여 팀 멤버(403) → TEAM 일정이면 공개 대상 밴드의 멤버(403)
  @Transactional(readOnly = true)
  public ScheduleResponse detail(Long scheduleId, Long userId) {
    Schedule schedule = findSchedule(scheduleId);
    findConcert(schedule.getConcertId());
    Set<Long> myBandIds =
        concertPermissionChecker.checkParticipant(schedule.getConcertId(), userId);
    if (schedule.getVisibility() == FeedVisibility.TEAM
        && Collections.disjoint(schedule.getBandIds(), myBandIds)) {
      throw new BusinessException(AuthErrorCode.FORBIDDEN);
    }
    FeedAuthorResponse author =
        FeedAuthorResponse.from(userRepository.findById(schedule.getAuthorUserId()).orElseThrow());
    List<FeedBandResponse> bands =
        bandRepository.findAllById(schedule.getBandIds()).stream()
            .sorted(Comparator.comparing(Band::getId))
            .map(FeedBandResponse::from)
            .toList();
    return ScheduleResponse.of(schedule, author, bands, userId);
  }

  private Schedule findSchedule(Long scheduleId) {
    return scheduleRepository
        .findById(scheduleId)
        .orElseThrow(() -> new BusinessException(ConcertErrorCode.SCHEDULE_NOT_FOUND));
  }

  // 삭제된 공연의 일정은 조회에서 빠지므로 수정·삭제도 막는다 (의사결정 D15)
  private Concert findConcert(Long concertId) {
    return concertRepository
        .findWithoutLockByIdAndDeletedAtIsNull(concertId)
        .orElseThrow(() -> new BusinessException(ConcertErrorCode.CONCERT_NOT_FOUND));
  }

  private void checkAuthor(Schedule schedule, Long userId) {
    if (!schedule.getAuthorUserId().equals(userId)) {
      throw new BusinessException(AuthErrorCode.FORBIDDEN);
    }
  }

  // ALL은 요청의 bandIds를 믿지 않는다. 믿으면 남의 밴드 이름이 일정에 찍힌다 (FeedService와 같은 규칙, 두 번째 사용처)
  private Set<Long> resolveBandIds(ScheduleWriteRequest request, Set<Long> myBandIds) {
    if (request.visibility() == FeedVisibility.ALL) {
      return myBandIds;
    }
    Set<Long> requested = new HashSet<>(request.bandIds());
    if (!myBandIds.containsAll(requested)) {
      throw new BusinessException(AuthErrorCode.FORBIDDEN);
    }
    return requested;
  }

  private Map<Long, FeedAuthorResponse> authors(List<Schedule> schedules) {
    return userRepository
        .findAllById(schedules.stream().map(Schedule::getAuthorUserId).distinct().toList())
        .stream()
        .collect(Collectors.toMap(User::getId, FeedAuthorResponse::from));
  }

  // 일정 id → 밴드 목록(밴드 id 오름차순). 일정마다 지연 로딩하지 않고 한 번에 읽는다
  private Map<Long, List<FeedBandResponse>> bandsBySchedule(List<Long> scheduleIds) {
    List<ScheduleRepository.ScheduleBand> rows = scheduleRepository.findBandRows(scheduleIds);
    Map<Long, FeedBandResponse> byBandId =
        bandRepository
            .findAllById(
                rows.stream().map(ScheduleRepository.ScheduleBand::getBandId).distinct().toList())
            .stream()
            .collect(Collectors.toMap(Band::getId, FeedBandResponse::from));
    return rows.stream()
        .filter(r -> byBandId.containsKey(r.getBandId()))
        .collect(
            Collectors.groupingBy(
                ScheduleRepository.ScheduleBand::getScheduleId,
                Collectors.mapping(
                    r -> byBandId.get(r.getBandId()),
                    Collectors.collectingAndThen(
                        Collectors.toList(),
                        l ->
                            l.stream()
                                .sorted(Comparator.comparing(FeedBandResponse::bandId))
                                .toList()))));
  }
}
