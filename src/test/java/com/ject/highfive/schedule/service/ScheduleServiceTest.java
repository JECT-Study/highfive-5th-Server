package com.ject.highfive.schedule.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

import com.ject.highfive.band.repository.BandRepository;
import com.ject.highfive.concert.entity.Concert;
import com.ject.highfive.concert.exception.ConcertErrorCode;
import com.ject.highfive.concert.repository.ConcertRepository;
import com.ject.highfive.concert.service.ConcertPermissionChecker;
import com.ject.highfive.feed.entity.FeedScope;
import com.ject.highfive.feed.entity.FeedVisibility;
import com.ject.highfive.global.exception.AuthErrorCode;
import com.ject.highfive.global.exception.BusinessException;
import com.ject.highfive.schedule.dto.ScheduleCreateResponse;
import com.ject.highfive.schedule.dto.ScheduleMonthResponse;
import com.ject.highfive.schedule.dto.ScheduleResponse;
import com.ject.highfive.schedule.dto.ScheduleWriteRequest;
import com.ject.highfive.schedule.entity.Schedule;
import com.ject.highfive.schedule.entity.ScheduleKind;
import com.ject.highfive.schedule.repository.ScheduleRepository;
import com.ject.highfive.support.ConcertFixture;
import com.ject.highfive.support.ScheduleFixture;
import com.ject.highfive.support.TestClock;
import com.ject.highfive.user.repository.UserRepository;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.YearMonth;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.test.util.ReflectionTestUtils;

@ExtendWith(MockitoExtension.class)
class ScheduleServiceTest {

  static final Long CONCERT_ID = 12L;
  static final Long SCHEDULE_ID = 40L;
  static final Long AUTHOR_ID = 7L;
  static final Long OTHER_USER_ID = 8L;
  static final Long BAND_A = 3L;
  static final Long BAND_B = 4L;
  static final Long STRANGER_BAND = 99L;
  static final LocalDate TODAY = TestClock.TODAY;

  @Mock ScheduleRepository scheduleRepository;
  @Mock ConcertRepository concertRepository;
  @Mock ConcertPermissionChecker concertPermissionChecker;
  @Mock UserRepository userRepository;
  @Mock BandRepository bandRepository;
  @Mock ApplicationEventPublisher eventPublisher;

  ScheduleService service;

  @BeforeEach
  void setUp() {
    service =
        new ScheduleService(
            scheduleRepository,
            concertRepository,
            concertPermissionChecker,
            userRepository,
            bandRepository,
            TestClock.fixed(),
            eventPublisher);
  }

  private ScheduleWriteRequest request(
      FeedVisibility visibility, List<Long> bandIds, LocalDate date) {
    return ScheduleFixture.request(visibility, bandIds, date);
  }

  private void givenConcertExists() {
    given(concertRepository.findWithoutLockByIdAndDeletedAtIsNull(CONCERT_ID))
        .willReturn(Optional.of(ConcertFixture.concert()));
  }

  private void givenConcertMissing() {
    given(concertRepository.findWithoutLockByIdAndDeletedAtIsNull(CONCERT_ID))
        .willReturn(Optional.empty());
  }

  private void givenParticipating(Long userId, Set<Long> myBandIds) {
    given(concertPermissionChecker.checkParticipant(CONCERT_ID, userId)).willReturn(myBandIds);
  }

  private void givenNotMember(Long userId) {
    given(concertPermissionChecker.checkParticipant(CONCERT_ID, userId))
        .willThrow(new BusinessException(AuthErrorCode.FORBIDDEN));
  }

  // 저장소가 id를 붙여 주는 것을 흉내 낸다
  private void givenSaveAssignsId() {
    given(scheduleRepository.save(any(Schedule.class)))
        .willAnswer(
            invocation -> {
              Schedule schedule = invocation.getArgument(0);
              ReflectionTestUtils.setField(schedule, "id", SCHEDULE_ID);
              return schedule;
            });
  }

  private Schedule capturedSave() {
    ArgumentCaptor<Schedule> captor = ArgumentCaptor.forClass(Schedule.class);
    verify(scheduleRepository).save(captor.capture());
    return captor.getValue();
  }

  // 내 밴드 A에만 TEAM으로 공개한 일정
  private Schedule givenScheduleExists(Long authorId, LocalDate date) {
    Schedule schedule =
        ScheduleFixture.schedule(
            CONCERT_ID, authorId, date, LocalTime.of(14, 0), FeedVisibility.TEAM, Set.of(BAND_A));
    given(scheduleRepository.findById(SCHEDULE_ID)).willReturn(Optional.of(schedule));
    return schedule;
  }

  private static void assertErrorCode(Throwable thrown, Object expected) {
    assertThat(thrown)
        .isInstanceOfSatisfying(
            BusinessException.class, e -> assertThat(e.getErrorCode()).isEqualTo(expected));
  }

  // ---- 등록 ----

  @Test
  @DisplayName("등록하면 일정을 저장하고 scheduleId를 돌려준다")
  void createSavesSchedule() {
    givenConcertExists();
    givenParticipating(AUTHOR_ID, Set.of(BAND_A, BAND_B));
    givenSaveAssignsId();

    ScheduleCreateResponse response =
        service.create(
            CONCERT_ID,
            AUTHOR_ID,
            request(FeedVisibility.TEAM, List.of(BAND_A), TODAY.plusDays(1)));

    assertThat(response.scheduleId()).isEqualTo(SCHEDULE_ID);
    verify(eventPublisher)
        .publishEvent(
            new ScheduleCreatedEvent(
                CONCERT_ID, SCHEDULE_ID, AUTHOR_ID, "1차 합주", FeedVisibility.TEAM, Set.of(BAND_A)));
    Schedule saved = capturedSave();
    assertThat(saved.getConcertId()).isEqualTo(CONCERT_ID);
    assertThat(saved.getAuthorUserId()).isEqualTo(AUTHOR_ID);
    assertThat(saved.getKind()).isEqualTo(ScheduleKind.PRACTICE);
    assertThat(saved.getDate()).isEqualTo(TODAY.plusDays(1));
    assertThat(saved.getBandIds()).containsExactly(BAND_A);
  }

  @Test
  @DisplayName("등록: ALL이면 요청의 bandIds는 무시하고 내 참여 밴드 전부를 저장한다")
  void allIgnoresRequestBandIds() {
    givenConcertExists();
    givenParticipating(AUTHOR_ID, Set.of(BAND_A, BAND_B));
    givenSaveAssignsId();

    service.create(
        CONCERT_ID, AUTHOR_ID, request(FeedVisibility.ALL, List.of(STRANGER_BAND), TODAY));

    assertThat(capturedSave().getBandIds()).containsExactlyInAnyOrder(BAND_A, BAND_B);
  }

  @Test
  @DisplayName("등록: TEAM에 같은 밴드 id를 두 번 보내도 한 번만 저장한다")
  void teamDeduplicatesBandIds() {
    givenConcertExists();
    givenParticipating(AUTHOR_ID, Set.of(BAND_A, BAND_B));
    givenSaveAssignsId();

    service.create(
        CONCERT_ID, AUTHOR_ID, request(FeedVisibility.TEAM, List.of(BAND_A, BAND_A), TODAY));

    assertThat(capturedSave().getBandIds()).containsExactly(BAND_A);
  }

  @Test
  @DisplayName("등록: TEAM에 내 밴드가 아닌 id가 섞이면 403이고 저장하지 않는다")
  void teamWithStrangerBandIsForbidden() {
    givenConcertExists();
    givenParticipating(AUTHOR_ID, Set.of(BAND_A));

    assertThatThrownBy(
            () ->
                service.create(
                    CONCERT_ID,
                    AUTHOR_ID,
                    request(FeedVisibility.TEAM, List.of(BAND_A, STRANGER_BAND), TODAY)))
        .satisfies(e -> assertErrorCode(e, AuthErrorCode.FORBIDDEN));
    verify(scheduleRepository, never()).save(any());
  }

  @Test
  @DisplayName("등록: 공연이 없으면 404가 멤버 확인(403)보다 먼저다")
  void createConcertMissingComesBeforeMemberCheck() {
    givenConcertMissing();

    assertThatThrownBy(
            () -> service.create(CONCERT_ID, AUTHOR_ID, request(FeedVisibility.ALL, null, TODAY)))
        .satisfies(e -> assertErrorCode(e, ConcertErrorCode.CONCERT_NOT_FOUND));
    verifyNoInteractions(concertPermissionChecker);
  }

  @Test
  @DisplayName("등록: 참여 팀 멤버가 아니면 403이다")
  void createNotMember() {
    givenConcertExists();
    givenNotMember(AUTHOR_ID);

    assertThatThrownBy(
            () -> service.create(CONCERT_ID, AUTHOR_ID, request(FeedVisibility.ALL, null, TODAY)))
        .satisfies(e -> assertErrorCode(e, AuthErrorCode.FORBIDDEN));
    verify(scheduleRepository, never()).save(any());
  }

  @Test
  @DisplayName("등록: 어제 날짜는 400 CONCERT_015, 오늘 날짜는 통과한다 (Clock은 Asia/Seoul 기준 오늘)")
  void createRejectsYesterdayButAcceptsToday() {
    givenConcertExists();
    givenParticipating(AUTHOR_ID, Set.of(BAND_A));

    assertThatThrownBy(
            () ->
                service.create(
                    CONCERT_ID, AUTHOR_ID, request(FeedVisibility.ALL, null, TODAY.minusDays(1))))
        .satisfies(e -> assertErrorCode(e, ConcertErrorCode.SCHEDULE_DATE_BEFORE_TODAY));
    verify(scheduleRepository, never()).save(any());

    givenSaveAssignsId();
    ScheduleCreateResponse response =
        service.create(CONCERT_ID, AUTHOR_ID, request(FeedVisibility.ALL, null, TODAY));
    assertThat(response.scheduleId()).isEqualTo(SCHEDULE_ID);
  }

  // ---- 수정 ----

  @Test
  @DisplayName("수정: 일정이 없으면 404 CONCERT_006이다")
  void updateScheduleMissing() {
    given(scheduleRepository.findById(SCHEDULE_ID)).willReturn(Optional.empty());

    assertThatThrownBy(
            () -> service.update(SCHEDULE_ID, AUTHOR_ID, request(FeedVisibility.ALL, null, TODAY)))
        .satisfies(e -> assertErrorCode(e, ConcertErrorCode.SCHEDULE_NOT_FOUND));
  }

  @Test
  @DisplayName("수정: 공연이 삭제됐으면 404 CONCERT_001이다 (D15)")
  void updateConcertDeleted() {
    givenScheduleExists(AUTHOR_ID, TODAY.plusDays(3));
    givenConcertMissing();

    assertThatThrownBy(
            () -> service.update(SCHEDULE_ID, AUTHOR_ID, request(FeedVisibility.ALL, null, TODAY)))
        .satisfies(e -> assertErrorCode(e, ConcertErrorCode.CONCERT_NOT_FOUND));
  }

  @Test
  @DisplayName("수정: 등록한 본인이 아니면 403이고 멤버 확인은 하지 않는다")
  void updateNotAuthor() {
    givenScheduleExists(AUTHOR_ID, TODAY.plusDays(3));
    givenConcertExists();

    assertThatThrownBy(
            () ->
                service.update(
                    SCHEDULE_ID, OTHER_USER_ID, request(FeedVisibility.ALL, null, TODAY)))
        .satisfies(e -> assertErrorCode(e, AuthErrorCode.FORBIDDEN));
    verifyNoInteractions(concertPermissionChecker);
  }

  @Test
  @DisplayName("수정: 등록한 뒤 팀을 나간 본인은 403이다")
  void updateAuthorLeftTeam() {
    givenScheduleExists(AUTHOR_ID, TODAY.plusDays(3));
    givenConcertExists();
    givenNotMember(AUTHOR_ID);

    assertThatThrownBy(
            () -> service.update(SCHEDULE_ID, AUTHOR_ID, request(FeedVisibility.ALL, null, TODAY)))
        .satisfies(e -> assertErrorCode(e, AuthErrorCode.FORBIDDEN));
  }

  @Test
  @DisplayName("수정: 내 밴드가 아닌 id를 TEAM으로 보내면 403이고 일정은 그대로다")
  void updateTeamWithStrangerBand() {
    givenConcertExists();
    givenParticipating(AUTHOR_ID, Set.of(BAND_A));
    Schedule schedule = givenScheduleExists(AUTHOR_ID, TODAY.plusDays(3));

    assertThatThrownBy(
            () ->
                service.update(
                    SCHEDULE_ID,
                    AUTHOR_ID,
                    request(FeedVisibility.TEAM, List.of(STRANGER_BAND), TODAY)))
        .satisfies(e -> assertErrorCode(e, AuthErrorCode.FORBIDDEN));
    assertThat(schedule.getBandIds()).containsExactly(BAND_A);
  }

  @Test
  @DisplayName("수정: 이미 지난 날짜의 일정도 고칠 수 있고, 값과 밴드가 요청대로 전부 바뀐다 (날짜 검사 없음)")
  void updateReplacesEverythingEvenForPastDate() {
    givenConcertExists();
    givenParticipating(AUTHOR_ID, Set.of(BAND_A, BAND_B));
    Schedule schedule = givenScheduleExists(AUTHOR_ID, TODAY.minusDays(5));
    ScheduleWriteRequest request =
        new ScheduleWriteRequest(
            "리허설",
            ScheduleKind.REHEARSAL,
            TODAY.minusDays(1),
            FeedVisibility.ALL,
            null,
            LocalTime.of(10, 0),
            null,
            null,
            null);

    service.update(SCHEDULE_ID, AUTHOR_ID, request);

    assertThat(schedule.getTitle()).isEqualTo("리허설");
    assertThat(schedule.getKind()).isEqualTo(ScheduleKind.REHEARSAL);
    assertThat(schedule.getDate()).isEqualTo(TODAY.minusDays(1));
    assertThat(schedule.getStartTime()).isEqualTo(LocalTime.of(10, 0));
    assertThat(schedule.getEndTime()).isNull();
    assertThat(schedule.getPlace()).isNull();
    assertThat(schedule.getVisibility()).isEqualTo(FeedVisibility.ALL);
    assertThat(schedule.getBandIds()).containsExactlyInAnyOrder(BAND_A, BAND_B);
  }

  // ---- 삭제 ----

  @Test
  @DisplayName("삭제: 등록한 본인이 아니면 403이고 지우지 않는다")
  void deleteNotAuthor() {
    givenScheduleExists(AUTHOR_ID, TODAY.plusDays(3));
    givenConcertExists();

    assertThatThrownBy(() -> service.delete(SCHEDULE_ID, OTHER_USER_ID))
        .satisfies(e -> assertErrorCode(e, AuthErrorCode.FORBIDDEN));
    verify(scheduleRepository, never()).delete(any());
  }

  @Test
  @DisplayName("삭제: 팀을 나간 등록자도 자기 일정은 지울 수 있다 (멤버 확인을 하지 않는다)")
  void deleteByAuthorWhoLeftTeam() {
    Schedule schedule = givenScheduleExists(AUTHOR_ID, TODAY.plusDays(3));
    givenConcertExists();

    service.delete(SCHEDULE_ID, AUTHOR_ID);

    verify(scheduleRepository).delete(schedule);
    verifyNoInteractions(concertPermissionChecker);
  }

  @Test
  @DisplayName("삭제: 일정이 없으면 404 CONCERT_006, 공연이 삭제됐으면 404 CONCERT_001이다")
  void deleteNotFound() {
    given(scheduleRepository.findById(SCHEDULE_ID)).willReturn(Optional.empty());
    assertThatThrownBy(() -> service.delete(SCHEDULE_ID, AUTHOR_ID))
        .satisfies(e -> assertErrorCode(e, ConcertErrorCode.SCHEDULE_NOT_FOUND));

    givenScheduleExists(AUTHOR_ID, TODAY.plusDays(3));
    givenConcertMissing();
    assertThatThrownBy(() -> service.delete(SCHEDULE_ID, AUTHOR_ID))
        .satisfies(e -> assertErrorCode(e, ConcertErrorCode.CONCERT_NOT_FOUND));
  }

  // ---- 월간 조회 ----

  static final YearMonth DEC = YearMonth.of(2026, 12);

  // findBandRows의 반환 한 줄
  record Row(Long scheduleId, Long bandId) implements ScheduleRepository.ScheduleBand {

    @Override
    public Long getScheduleId() {
      return scheduleId;
    }

    @Override
    public Long getBandId() {
      return bandId;
    }
  }

  private Schedule withId(Schedule schedule, Long id) {
    ReflectionTestUtils.setField(schedule, "id", id);
    return schedule;
  }

  @Test
  @DisplayName("월간: 그 달 범위로 읽고, 작성자·밴드(id 오름차순)·isMine을 채우고, 공연 날짜를 함께 내려준다")
  void monthMapsItems() {
    givenConcertExists();
    givenParticipating(AUTHOR_ID, Set.of(BAND_A));
    Schedule mine =
        withId(
            ScheduleFixture.schedule(
                CONCERT_ID,
                AUTHOR_ID,
                TODAY,
                LocalTime.of(14, 0),
                FeedVisibility.TEAM,
                Set.of(BAND_A, BAND_B)),
            40L);
    Schedule others =
        withId(
            ScheduleFixture.schedule(
                CONCERT_ID, OTHER_USER_ID, TODAY, null, FeedVisibility.ALL, Set.of(BAND_B)),
            41L);
    given(
            scheduleRepository.findVisible(
                eq(CONCERT_ID),
                eq(LocalDate.of(2026, 12, 1)),
                eq(LocalDate.of(2026, 12, 31)),
                eq(Set.of(BAND_A)),
                eq(false)))
        .willReturn(List.of(mine, others));
    given(scheduleRepository.findBandRows(List.of(40L, 41L)))
        .willReturn(List.of(new Row(40L, BAND_B), new Row(40L, BAND_A), new Row(41L, BAND_B)));
    given(bandRepository.findAllById(any()))
        .willReturn(
            List.of(ScheduleFixture.band(BAND_A, "새벽세시"), ScheduleFixture.band(BAND_B, "오프비트")));
    given(userRepository.findAllById(any()))
        .willReturn(
            List.of(
                ScheduleFixture.user(AUTHOR_ID, "기타리스트"),
                ScheduleFixture.user(OTHER_USER_ID, "드러머")));

    ScheduleMonthResponse response = service.month(CONCERT_ID, AUTHOR_ID, DEC, FeedScope.ALL);

    assertThat(response.performDate()).isEqualTo(LocalDate.of(2999, 12, 20));
    assertThat(response.startTime()).isNull();
    assertThat(response.schedules()).hasSize(2);
    ScheduleResponse first = response.schedules().get(0);
    assertThat(first.scheduleId()).isEqualTo(40L);
    assertThat(first.isMine()).isTrue();
    assertThat(first.author().nickname()).isEqualTo("기타리스트");
    assertThat(first.bands())
        .extracting(b -> b.bandId() + ":" + b.bandName())
        .containsExactly("3:새벽세시", "4:오프비트");
    ScheduleResponse second = response.schedules().get(1);
    assertThat(second.isMine()).isFalse();
    assertThat(second.startTime()).isNull();
    assertThat(second.bands()).extracting(b -> b.bandId()).containsExactly(BAND_B);
  }

  @Test
  @DisplayName("월간: scope=TEAM이면 teamOnly=true로 읽는다")
  void monthTeamScope() {
    givenConcertExists();
    givenParticipating(AUTHOR_ID, Set.of(BAND_A, BAND_B));
    given(
            scheduleRepository.findVisible(
                eq(CONCERT_ID), any(), any(), eq(Set.of(BAND_A, BAND_B)), eq(true)))
        .willReturn(List.of());

    service.month(CONCERT_ID, AUTHOR_ID, DEC, FeedScope.TEAM);

    verify(scheduleRepository)
        .findVisible(eq(CONCERT_ID), any(), any(), eq(Set.of(BAND_A, BAND_B)), eq(true));
  }

  @Test
  @DisplayName("월간: 일정이 없으면 빈 목록이고 작성자·밴드는 읽지 않는다")
  void monthEmpty() {
    givenConcertExists();
    givenParticipating(AUTHOR_ID, Set.of(BAND_A));
    given(scheduleRepository.findVisible(eq(CONCERT_ID), any(), any(), any(), eq(false)))
        .willReturn(List.of());

    ScheduleMonthResponse response = service.month(CONCERT_ID, AUTHOR_ID, DEC, FeedScope.ALL);

    assertThat(response.schedules()).isEmpty();
    verifyNoInteractions(userRepository, bandRepository);
  }

  @Test
  @DisplayName("월간: 공연 날짜·시작 시간이 미정(null)이어도 응답이 만들어진다")
  void monthWithUndecidedPerformDate() {
    Concert concert = ConcertFixture.concert();
    ReflectionTestUtils.setField(concert, "performDate", null);
    given(concertRepository.findWithoutLockByIdAndDeletedAtIsNull(CONCERT_ID))
        .willReturn(Optional.of(concert));
    givenParticipating(AUTHOR_ID, Set.of(BAND_A));
    given(scheduleRepository.findVisible(eq(CONCERT_ID), any(), any(), any(), eq(false)))
        .willReturn(List.of());

    ScheduleMonthResponse response = service.month(CONCERT_ID, AUTHOR_ID, DEC, FeedScope.ALL);

    assertThat(response.performDate()).isNull();
    assertThat(response.startTime()).isNull();
  }

  @Test
  @DisplayName("월간: 공연이 없으면 404, 참여 팀 멤버가 아니면 403이다")
  void monthAccessChecks() {
    givenConcertMissing();
    assertThatThrownBy(() -> service.month(CONCERT_ID, AUTHOR_ID, DEC, FeedScope.ALL))
        .satisfies(e -> assertErrorCode(e, ConcertErrorCode.CONCERT_NOT_FOUND));

    givenConcertExists();
    givenNotMember(AUTHOR_ID);
    assertThatThrownBy(() -> service.month(CONCERT_ID, AUTHOR_ID, DEC, FeedScope.ALL))
        .satisfies(e -> assertErrorCode(e, AuthErrorCode.FORBIDDEN));
  }

  // ---- 상세 ----

  @Test
  @DisplayName("상세: 일정 없음 404 CONCERT_006, 삭제된 공연 404 CONCERT_001, 멤버 아님 403")
  void detailAccessChecks() {
    given(scheduleRepository.findById(SCHEDULE_ID)).willReturn(Optional.empty());
    assertThatThrownBy(() -> service.detail(SCHEDULE_ID, AUTHOR_ID))
        .satisfies(e -> assertErrorCode(e, ConcertErrorCode.SCHEDULE_NOT_FOUND));

    givenScheduleExists(AUTHOR_ID, TODAY);
    givenConcertMissing();
    assertThatThrownBy(() -> service.detail(SCHEDULE_ID, AUTHOR_ID))
        .satisfies(e -> assertErrorCode(e, ConcertErrorCode.CONCERT_NOT_FOUND));

    givenConcertExists();
    givenNotMember(AUTHOR_ID);
    assertThatThrownBy(() -> service.detail(SCHEDULE_ID, AUTHOR_ID))
        .satisfies(e -> assertErrorCode(e, AuthErrorCode.FORBIDDEN));
  }

  @Test
  @DisplayName("상세: TEAM 일정은 공개 대상 밴드의 멤버만, 다른 팀 멤버는 403이다")
  void detailTeamScheduleForbiddenToOtherTeam() {
    givenScheduleExists(AUTHOR_ID, TODAY); // TEAM, 밴드 A
    givenConcertExists();
    givenParticipating(OTHER_USER_ID, Set.of(BAND_B));

    assertThatThrownBy(() -> service.detail(SCHEDULE_ID, OTHER_USER_ID))
        .satisfies(e -> assertErrorCode(e, AuthErrorCode.FORBIDDEN));
  }

  @Test
  @DisplayName("상세: 공개 대상 밴드의 멤버에게는 작성자·밴드·isMine을 채워 돌려준다")
  void detailReturnsSchedule() {
    Schedule schedule = givenScheduleExists(AUTHOR_ID, TODAY);
    ReflectionTestUtils.setField(schedule, "id", SCHEDULE_ID);
    givenConcertExists();
    givenParticipating(OTHER_USER_ID, Set.of(BAND_A, BAND_B));
    given(userRepository.findById(AUTHOR_ID))
        .willReturn(Optional.of(ScheduleFixture.user(AUTHOR_ID, "기타리스트")));
    given(bandRepository.findAllById(Set.of(BAND_A)))
        .willReturn(List.of(ScheduleFixture.band(BAND_A, "새벽세시")));

    ScheduleResponse response = service.detail(SCHEDULE_ID, OTHER_USER_ID);

    assertThat(response.scheduleId()).isEqualTo(SCHEDULE_ID);
    assertThat(response.isMine()).isFalse();
    assertThat(response.author().userId()).isEqualTo(AUTHOR_ID);
    assertThat(response.bands()).extracting(b -> b.bandName()).containsExactly("새벽세시");
  }

  @Test
  @DisplayName("상세: 전체 공개 일정은 밴드가 달라도 참여 팀 멤버면 볼 수 있다")
  void detailAllScheduleVisibleToAnyMember() {
    Schedule schedule =
        ScheduleFixture.schedule(
            CONCERT_ID, AUTHOR_ID, TODAY, null, FeedVisibility.ALL, Set.of(BAND_A));
    ReflectionTestUtils.setField(schedule, "id", SCHEDULE_ID);
    given(scheduleRepository.findById(SCHEDULE_ID)).willReturn(Optional.of(schedule));
    givenConcertExists();
    givenParticipating(OTHER_USER_ID, Set.of(BAND_B));
    given(userRepository.findById(AUTHOR_ID))
        .willReturn(Optional.of(ScheduleFixture.user(AUTHOR_ID, "기타리스트")));
    given(bandRepository.findAllById(Set.of(BAND_A)))
        .willReturn(List.of(ScheduleFixture.band(BAND_A, "새벽세시")));

    ScheduleResponse response = service.detail(SCHEDULE_ID, OTHER_USER_ID);

    assertThat(response.scheduleId()).isEqualTo(SCHEDULE_ID);
  }

  // ---- 끝난 공연 (JECT-321) ----

  private void givenConcertEnded() {
    given(concertRepository.findWithoutLockByIdAndDeletedAtIsNull(CONCERT_ID))
        .willReturn(Optional.of(ConcertFixture.endedConcert()));
  }

  @Test
  @DisplayName("등록: 끝난 공연이면 409 CONCERT_017이고 저장하지 않는다")
  void createEndedConcertRejected() {
    givenConcertEnded();
    givenParticipating(AUTHOR_ID, Set.of(BAND_A));

    assertThatThrownBy(
            () ->
                service.create(
                    CONCERT_ID, AUTHOR_ID, request(FeedVisibility.ALL, null, TODAY.plusDays(1))))
        .isInstanceOf(BusinessException.class)
        .extracting(e -> ((BusinessException) e).getErrorCode())
        .isEqualTo(ConcertErrorCode.CONCERT_ENDED);
    verifyNoInteractions(scheduleRepository, eventPublisher);
  }

  @Test
  @DisplayName("등록: 끝난 공연이어도 참여 팀 멤버가 아니면 403이다")
  void createEndedByNonMemberIsForbidden() {
    givenConcertEnded();
    givenNotMember(AUTHOR_ID);

    assertThatThrownBy(
            () ->
                service.create(
                    CONCERT_ID, AUTHOR_ID, request(FeedVisibility.ALL, null, TODAY.plusDays(1))))
        .isInstanceOf(BusinessException.class)
        .extracting(e -> ((BusinessException) e).getErrorCode())
        .isEqualTo(AuthErrorCode.FORBIDDEN);
  }

  @Test
  @DisplayName("수정: 끝난 공연이면 409 CONCERT_017이다")
  void updateEndedConcertRejected() {
    givenScheduleExists(AUTHOR_ID, TODAY.plusDays(3));
    givenConcertEnded();
    givenParticipating(AUTHOR_ID, Set.of(BAND_A));

    assertThatThrownBy(
            () ->
                service.update(
                    SCHEDULE_ID, AUTHOR_ID, request(FeedVisibility.ALL, null, TODAY.plusDays(3))))
        .isInstanceOf(BusinessException.class)
        .extracting(e -> ((BusinessException) e).getErrorCode())
        .isEqualTo(ConcertErrorCode.CONCERT_ENDED);
  }

  @Test
  @DisplayName("삭제: 끝난 공연이어도 등록자는 자기 일정을 지울 수 있다")
  void deleteEndedConcertAllowed() {
    Schedule schedule = givenScheduleExists(AUTHOR_ID, TODAY.plusDays(3));
    givenConcertEnded();

    service.delete(SCHEDULE_ID, AUTHOR_ID);

    verify(scheduleRepository).delete(schedule);
  }
}
