package com.ject.highfive.booking.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;

import com.ject.highfive.booking.dto.PublicTicketPageResponse;
import com.ject.highfive.booking.repository.BookingRepository;
import com.ject.highfive.concert.entity.Genre;
import com.ject.highfive.support.TestClock;
import com.ject.highfive.support.TicketPageFixture;
import com.ject.highfive.ticket.dto.ConcertSnapshot;
import com.ject.highfive.ticket.entity.TicketPage;
import com.ject.highfive.ticket.entity.TicketPageStatus;
import com.ject.highfive.ticket.exception.TicketErrorCode;
import com.ject.highfive.ticket.repository.TicketPageRepository;
import com.ject.highfive.ticket.service.ConcertSnapshotMapper;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class PublicTicketPageServiceTest {

  private static final String SLUG = "abc";

  @Mock TicketPageRepository ticketPageRepository;
  @Mock BookingRepository bookingRepository;
  @Mock ConcertSnapshotMapper concertSnapshotMapper;
  @Spy Clock clock = TestClock.fixed();
  @InjectMocks PublicTicketPageService service;

  // TestClock 오늘(2026-01-10) 기준으로 날짜를 고른다
  private ConcertSnapshot snapshot(LocalDate performDate) {
    return new ConcertSnapshot(
        "겨울 합동공연",
        List.of(Genre.ROCK),
        null,
        performDate,
        LocalTime.of(19, 0),
        LocalTime.of(21, 0),
        "SEOUL",
        "홍대 롤링홀",
        null,
        null,
        List.of(
            new ConcertSnapshot.Team(3L, "소음공장", 1, List.of()),
            new ConcertSnapshot.Team(4L, "오프비트", 2, List.of())));
  }

  private TicketPage givenPage(LocalDate performDate, long soldCount) {
    TicketPage page = TicketPageFixture.ticketPage(1L);
    given(ticketPageRepository.findBySlugAndDeactivatedAtIsNull(SLUG))
        .willReturn(Optional.of(page));
    given(concertSnapshotMapper.read(any())).willReturn(snapshot(performDate));
    given(bookingRepository.sumQuantityExcept(any(), any())).willReturn(soldCount);
    return page;
  }

  @Test
  @DisplayName("남은 수량은 판매 한도에서 취소되지 않은 신청 수량을 뺀 값이다")
  void calculatesRemainingCount() {
    givenPage(LocalDate.of(2026, 2, 1), 30);

    PublicTicketPageResponse response = service.get(SLUG);

    // TicketPageFixture의 판매 한도는 100
    assertThat(response.remainingCount()).isEqualTo(70);
    assertThat(response.status()).isEqualTo(TicketPageStatus.SELLING);
  }

  @Test
  @DisplayName("초대 밴드 선택지는 출연 팀 순서대로다")
  void listsInvitedBandsFromLineup() {
    givenPage(LocalDate.of(2026, 2, 1), 0);

    assertThat(service.get(SLUG).invitedBands())
        .extracting(PublicTicketPageResponse.InvitedBand::name)
        .containsExactly("소음공장", "오프비트");
  }

  @Test
  @DisplayName("일시중지한 페이지는 PAUSED로 보여 준다")
  void showsPausedStatus() {
    TicketPage page = givenPage(LocalDate.of(2026, 2, 1), 0);
    page.pause();

    assertThat(service.get(SLUG).status()).isEqualTo(TicketPageStatus.PAUSED);
  }

  @Test
  @DisplayName("공연 시작이 지났으면 마감으로 보여 준다")
  void showsClosedAfterPerformStart() {
    givenPage(LocalDate.of(2026, 1, 9), 0);

    assertThat(service.get(SLUG).status()).isEqualTo(TicketPageStatus.CLOSED);
  }

  @Test
  @DisplayName("없는 링크나 다시 만들기 전의 링크는 TICKET_001")
  void rejectsUnknownSlug() {
    given(ticketPageRepository.findBySlugAndDeactivatedAtIsNull(SLUG)).willReturn(Optional.empty());

    assertThatThrownBy(() -> service.get(SLUG))
        .extracting("errorCode")
        .isEqualTo(TicketErrorCode.TICKET_PAGE_NOT_FOUND);
  }
}
