package com.ject.highfive.ticket.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.willThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import com.ject.highfive.booking.repository.BookingRepository;
import com.ject.highfive.concert.entity.Concert;
import com.ject.highfive.concert.entity.ConcertStatus;
import com.ject.highfive.concert.entity.Genre;
import com.ject.highfive.concert.repository.ConcertRepository;
import com.ject.highfive.concert.service.ConcertPermissionChecker;
import com.ject.highfive.global.exception.AuthErrorCode;
import com.ject.highfive.global.exception.BusinessException;
import com.ject.highfive.support.TestClock;
import com.ject.highfive.support.TicketPageFixture;
import com.ject.highfive.ticket.dto.AccountOwnerChangeRequest;
import com.ject.highfive.ticket.dto.ConcertSnapshot;
import com.ject.highfive.ticket.dto.TicketPageCreateRequest;
import com.ject.highfive.ticket.dto.TicketPageCreateResponse;
import com.ject.highfive.ticket.dto.TicketPageResponse;
import com.ject.highfive.ticket.entity.TicketPage;
import com.ject.highfive.ticket.entity.TicketPageStatus;
import com.ject.highfive.ticket.event.AccountOwnerChangedEvent;
import com.ject.highfive.ticket.exception.TicketErrorCode;
import com.ject.highfive.ticket.repository.TicketPageRepository;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.test.util.ReflectionTestUtils;

@ExtendWith(MockitoExtension.class)
class TicketPageServiceTest {

  private static final Long USER_ID = 10L;
  private static final Long HOST_BAND_ID = 3L;
  private static final Long CONCERT_ID = 12L;
  private static final LocalDate PERFORM_DATE = LocalDate.of(2026, 2, 1);
  private static final LocalTime START = LocalTime.of(19, 0);
  private static final LocalDateTime PERFORM_START = PERFORM_DATE.atTime(START);

  @Mock TicketPageRepository ticketPageRepository;
  @Mock ConcertRepository concertRepository;
  @Mock ConcertPermissionChecker concertPermissionChecker;
  @Mock ConcertSnapshotMapper concertSnapshotMapper;
  @Spy Clock clock = TestClock.fixed();
  @InjectMocks TicketPageService service;
  @Mock AccountOwnerReader accountOwnerReader;
  @Mock BookingRepository bookingRepository;
  @Mock ApplicationEventPublisher eventPublisher;

  private Concert concert(LocalDate performDate, LocalTime startTime) {
    Concert concert =
        Concert.builder()
            .hostBandId(HOST_BAND_ID)
            .createdBy(USER_ID)
            .title("겨울 합동공연")
            .recruitTeamCount(3)
            .performDate(performDate)
            .startTime(startTime)
            .endTime(startTime == null ? null : startTime.plusHours(2))
            .genres(List.of(Genre.ROCK))
            .build();
    ReflectionTestUtils.setField(concert, "id", CONCERT_ID);
    return concert;
  }

  private TicketPageCreateRequest request(LocalDateTime cancelDeadline, String phone, String link) {
    return new TicketPageCreateRequest(
        15000,
        100,
        cancelDeadline,
        "국민은행",
        "123456-01-234567",
        "홍길동",
        phone,
        link,
        null,
        null,
        true);
  }

  private void givenConcert(Concert concert) {
    given(concertRepository.findByIdAndDeletedAtIsNull(CONCERT_ID))
        .willReturn(Optional.of(concert));
  }

  @Test
  @DisplayName("취소 마감을 비우면 공연 시작으로 저장하고, 공연이 판매 중이 된다")
  void createsWithDefaultCancelDeadlineAndStartsSelling() {
    Concert concert = concert(PERFORM_DATE, START);
    givenConcert(concert);
    given(ticketPageRepository.findByConcertIdAndDeactivatedAtIsNull(CONCERT_ID))
        .willReturn(Optional.empty());
    given(concertSnapshotMapper.write(concert)).willReturn("{}");
    given(ticketPageRepository.save(any(TicketPage.class))).willAnswer(inv -> inv.getArgument(0));

    TicketPageCreateResponse response =
        service.create(CONCERT_ID, USER_ID, request(null, "010-1234-5678", null));

    ArgumentCaptor<TicketPage> saved = ArgumentCaptor.forClass(TicketPage.class);
    verify(ticketPageRepository).save(saved.capture());
    assertThat(saved.getValue().getCancelDeadline()).isEqualTo(PERFORM_START);
    assertThat(saved.getValue().getAccountOwnerUserId()).isEqualTo(USER_ID);
    assertThat(saved.getValue().getSlug()).hasSize(32);
    assertThat(concert.getStatus()).isEqualTo(ConcertStatus.SELLING);
    assertThat(response.created()).isTrue();
  }

  @Test
  @DisplayName("이미 페이지가 있으면 새로 만들지 않고 기존 페이지를 돌려준다")
  void returnsExistingPage() {
    givenConcert(concert(PERFORM_DATE, START));
    TicketPage existing = TicketPageFixture.ticketPage(CONCERT_ID);
    given(ticketPageRepository.findByConcertIdAndDeactivatedAtIsNull(CONCERT_ID))
        .willReturn(Optional.of(existing));

    TicketPageCreateResponse response =
        service.create(CONCERT_ID, USER_ID, request(null, "010-1234-5678", null));

    assertThat(response.created()).isFalse();
    assertThat(response.slug()).isEqualTo(existing.getSlug());
    verify(ticketPageRepository, never()).save(any());
  }

  @Test
  @DisplayName("주최 대표자가 아니면 403이고 저장하지 않는다")
  void rejectsNonLeader() {
    givenConcert(concert(PERFORM_DATE, START));
    willThrow(new BusinessException(AuthErrorCode.FORBIDDEN))
        .given(concertPermissionChecker)
        .checkLeader(USER_ID, HOST_BAND_ID);

    assertThatThrownBy(
            () -> service.create(CONCERT_ID, USER_ID, request(null, "010-1234-5678", null)))
        .isInstanceOf(BusinessException.class)
        .extracting("errorCode")
        .isEqualTo(AuthErrorCode.FORBIDDEN);
    verify(ticketPageRepository, never()).save(any());
  }

  @Test
  @DisplayName("문의 전화번호와 링크가 모두 비어 있으면 거절한다")
  void rejectsWithoutContact() {
    assertThatThrownBy(() -> service.create(CONCERT_ID, USER_ID, request(null, "", null)))
        .extracting("errorCode")
        .isEqualTo(TicketErrorCode.CONTACT_REQUIRED);
  }

  @Test
  @DisplayName("공연 시작 시간이 미정이면 만들 수 없다")
  void rejectsWithoutPerformSchedule() {
    givenConcert(concert(PERFORM_DATE, null));
    given(ticketPageRepository.findByConcertIdAndDeactivatedAtIsNull(CONCERT_ID))
        .willReturn(Optional.empty());

    assertThatThrownBy(
            () -> service.create(CONCERT_ID, USER_ID, request(null, "010-1234-5678", null)))
        .extracting("errorCode")
        .isEqualTo(TicketErrorCode.PERFORM_SCHEDULE_REQUIRED);
  }

  @Test
  @DisplayName("취소 마감이 공연 시작보다 늦으면 거절한다")
  void rejectsCancelDeadlineAfterPerformStart() {
    givenConcert(concert(PERFORM_DATE, START));
    given(ticketPageRepository.findByConcertIdAndDeactivatedAtIsNull(CONCERT_ID))
        .willReturn(Optional.empty());

    assertThatThrownBy(
            () ->
                service.create(
                    CONCERT_ID,
                    USER_ID,
                    request(PERFORM_START.plusMinutes(1), "010-1234-5678", null)))
        .extracting("errorCode")
        .isEqualTo(TicketErrorCode.CANCEL_DEADLINE_AFTER_PERFORM_START);
  }

  private ConcertSnapshot snapshot(LocalDate date, LocalTime start) {
    return new ConcertSnapshot(
        "겨울 합동공연",
        List.of(Genre.ROCK),
        null,
        date,
        start,
        start.plusHours(2),
        null,
        null,
        null,
        null,
        List.of());
  }

  // 공연과 활성 페이지만 준비한다 (판매 상태를 보지 않는 계좌 주인 변경용)
  private TicketPage givenActivePage() {
    givenConcert(concert(PERFORM_DATE, START));
    TicketPage page = TicketPageFixture.ticketPage(CONCERT_ID);
    given(ticketPageRepository.findByConcertIdAndDeactivatedAtIsNull(CONCERT_ID))
        .willReturn(Optional.of(page));
    return page;
  }

  // 판매 상태를 확인하는 일시중지·재개·마감·다시 만들기용. 스냅샷으로 공연 시작 시각을 읽는다
  private TicketPage givenManagedPage() {
    TicketPage page = givenActivePage();
    given(concertSnapshotMapper.read(any())).willReturn(snapshot(PERFORM_DATE, START));
    return page;
  }

  @Test
  @DisplayName("판매 중이면 일시중지하고, 일시중지면 재개한다")
  void pausesAndResumes() {
    TicketPage page = givenManagedPage();

    service.pause(CONCERT_ID, USER_ID);
    assertThat(page.getStatus()).isEqualTo(TicketPageStatus.PAUSED);

    service.resume(CONCERT_ID, USER_ID);
    assertThat(page.getStatus()).isEqualTo(TicketPageStatus.SELLING);
  }

  @Test
  @DisplayName("이미 마감한 페이지는 일시중지할 수 없다")
  void cannotPauseClosedPage() {
    TicketPage page = givenManagedPage();
    page.close();

    assertThatThrownBy(() -> service.pause(CONCERT_ID, USER_ID))
        .extracting("errorCode")
        .isEqualTo(TicketErrorCode.INVALID_STATUS_TRANSITION);
  }

  @Test
  @DisplayName("공연 시작이 지나면 DB가 판매 중이어도 마감으로 보고 일시중지를 거절한다")
  void treatsStartedConcertAsClosed() {
    givenManagedPage();
    // TestClock 오늘(2026-01-10)보다 이른 공연
    given(concertSnapshotMapper.read(any())).willReturn(snapshot(LocalDate.of(2026, 1, 9), START));

    assertThatThrownBy(() -> service.pause(CONCERT_ID, USER_ID))
        .extracting("errorCode")
        .isEqualTo(TicketErrorCode.INVALID_STATUS_TRANSITION);
  }

  @Test
  @DisplayName("마감한 페이지를 다시 만들면 이전 페이지는 비활성이 되고 새 slug로 만들어진다")
  void recreatesClosedPage() {
    TicketPage old = givenManagedPage();
    old.close();
    given(concertSnapshotMapper.write(any())).willReturn("{}");
    given(ticketPageRepository.save(any(TicketPage.class))).willAnswer(inv -> inv.getArgument(0));

    TicketPageCreateResponse response =
        service.recreate(CONCERT_ID, USER_ID, request(null, "010-1234-5678", null));

    assertThat(old.isActive()).isFalse();
    assertThat(response.created()).isTrue();
    assertThat(response.slug()).isNotEqualTo(old.getSlug());
  }

  @Test
  @DisplayName("마감하지 않은 페이지는 다시 만들 수 없다")
  void cannotRecreateSellingPage() {
    givenManagedPage();

    assertThatThrownBy(
            () -> service.recreate(CONCERT_ID, USER_ID, request(null, "010-1234-5678", null)))
        .extracting("errorCode")
        .isEqualTo(TicketErrorCode.INVALID_STATUS_TRANSITION);
    verify(ticketPageRepository, never()).save(any());
  }

  @Test
  @DisplayName("참여 팀 멤버를 계좌 주인으로 지정한다")
  void changesAccountOwner() {
    TicketPage page = givenActivePage();
    given(concertPermissionChecker.participantBandIds(CONCERT_ID, 15L))
        .willReturn(Set.of(HOST_BAND_ID));

    service.changeAccountOwner(CONCERT_ID, USER_ID, new AccountOwnerChangeRequest(15L));

    assertThat(page.getAccountOwnerUserId()).isEqualTo(15L);

    verify(eventPublisher).publishEvent(new AccountOwnerChangedEvent(CONCERT_ID, 15L, USER_ID));
  }

  @Test
  @DisplayName("참여 팀 멤버가 아니면 계좌 주인으로 지정할 수 없다")
  void rejectsNonParticipantOwner() {
    TicketPage page = givenActivePage();
    given(concertPermissionChecker.participantBandIds(CONCERT_ID, 15L)).willReturn(Set.of());

    assertThatThrownBy(
            () ->
                service.changeAccountOwner(CONCERT_ID, USER_ID, new AccountOwnerChangeRequest(15L)))
        .extracting("errorCode")
        .isEqualTo(TicketErrorCode.NOT_PARTICIPANT_MEMBER);
    assertThat(page.getAccountOwnerUserId()).isNotEqualTo(15L);
  }

  @Test
  @DisplayName("신청 매수, 입금 확인 매수, 남은 매수를 함께 준다")
  void getsSalesCounts() {
    given(concertRepository.findWithoutLockByIdAndDeletedAtIsNull(CONCERT_ID))
        .willReturn(Optional.of(concert(PERFORM_DATE, START)));
    TicketPage page = TicketPageFixture.ticketPage(CONCERT_ID);
    given(ticketPageRepository.findByConcertIdAndDeactivatedAtIsNull(CONCERT_ID))
        .willReturn(Optional.of(page));
    given(concertSnapshotMapper.read(any())).willReturn(snapshot(PERFORM_DATE, START));
    given(bookingRepository.sumQuantityExcept(any(), any())).willReturn(30L);
    given(bookingRepository.sumQuantityByStatusIn(any(), any())).willReturn(12L);

    TicketPageResponse response = service.get(CONCERT_ID, USER_ID);

    assertThat(response.appliedCount()).isEqualTo(30);
    assertThat(response.paidCount()).isEqualTo(12);
    // TicketPageFixture 판매 한도 100
    assertThat(response.remainingCount()).isEqualTo(70);
  }

  @Test
  @DisplayName("지금 계좌 주인을 다시 고르면 알림 이벤트를 내지 않는다")
  void sameAccountOwnerPublishesNothing() {
    TicketPage page = givenActivePage();
    Long currentOwner = page.getAccountOwnerUserId();
    given(concertPermissionChecker.participantBandIds(CONCERT_ID, currentOwner))
        .willReturn(Set.of(HOST_BAND_ID));

    service.changeAccountOwner(CONCERT_ID, USER_ID, new AccountOwnerChangeRequest(currentOwner));

    assertThat(page.getAccountOwnerUserId()).isEqualTo(currentOwner);
    verify(eventPublisher, never()).publishEvent(any());
  }
}
