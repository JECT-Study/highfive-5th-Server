package com.ject.highfive.booking.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.ject.highfive.band.entity.Band;
import com.ject.highfive.band.repository.BandRepository;
import com.ject.highfive.booking.dto.MyTicketRequest;
import com.ject.highfive.booking.entity.Booking;
import com.ject.highfive.booking.exception.BookingErrorCode;
import com.ject.highfive.booking.repository.BookingRepository;
import com.ject.highfive.concert.repository.ConcertRepository;
import com.ject.highfive.global.exception.BusinessException;
import com.ject.highfive.support.BandFixture;
import com.ject.highfive.support.BookingFixture;
import com.ject.highfive.support.ConcertFixture;
import com.ject.highfive.support.MySqlIntegrationTest;
import com.ject.highfive.support.TicketPageFixture;
import com.ject.highfive.ticket.entity.TicketPage;
import com.ject.highfive.ticket.repository.TicketPageRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.util.ReflectionTestUtils;

// 실패 횟수가 새 트랜잭션에 저장돼, 취소(예외 롤백)·조회(읽기 전용)에서도 남는지 실제 DB로 본다
@MySqlIntegrationTest
class MyTicketLookupLockIntegrationTest {

  private static final String PHONE = "01012345678";
  private static final MyTicketRequest WRONG = new MyTicketRequest("010-1234-5678", "0000");
  private static final MyTicketRequest RIGHT = new MyTicketRequest("010-1234-5678", "1234");

  @Autowired MyTicketService myTicketService;
  @Autowired BookingRepository bookingRepository;
  @Autowired TicketPageRepository ticketPageRepository;
  @Autowired ConcertRepository concertRepository;
  @Autowired BandRepository bandRepository;
  @Autowired PasswordEncoder passwordEncoder;

  private Band band;
  private TicketPage page;
  private Booking booking;

  @BeforeEach
  void setUp() {
    band = bandRepository.saveAndFlush(BandFixture.band());
    Long concertId = concertRepository.saveAndFlush(ConcertFixture.concert(band.getId())).getId();
    page = ticketPageRepository.saveAndFlush(TicketPageFixture.ticketPage(concertId));
    Booking created = BookingFixture.booking(page.getId(), PHONE);
    // 맞는 비밀번호도 시험하려고 실제 BCrypt 해시를 넣는다
    ReflectionTestUtils.setField(created, "passwordHash", passwordEncoder.encode("1234"));
    booking = bookingRepository.saveAndFlush(created);
  }

  @AfterEach
  void cleanUp() {
    bookingRepository.deleteAll();
    ticketPageRepository.deleteAll();
    concertRepository.deleteAll();
    bandRepository.delete(band);
  }

  private Booking reload() {
    return bookingRepository.findById(booking.getId()).orElseThrow();
  }

  private void assertError(Runnable call, BookingErrorCode expected) {
    assertThatThrownBy(call::run)
        .isInstanceOf(BusinessException.class)
        .extracting("errorCode")
        .isEqualTo(expected);
  }

  @Test
  @DisplayName("취소에서 틀려도 실패 횟수가 롤백되지 않고, 5번째에 잠긴다")
  void cancelFailuresSurviveRollback() {
    for (int i = 0; i < 4; i++) {
      assertError(
          () -> myTicketService.cancel(page.getSlug(), WRONG), BookingErrorCode.LOOKUP_FAILED);
    }
    assertThat(reload().getLookupFailedCount()).isEqualTo(4);

    assertError(
        () -> myTicketService.cancel(page.getSlug(), WRONG), BookingErrorCode.LOOKUP_LOCKED);

    Booking locked = reload();
    assertThat(locked.getLookupFailedCount()).isEqualTo(5);
    assertThat(locked.getLookupLockedUntil()).isNotNull();
  }

  @Test
  @DisplayName("조회(읽기 전용)에서 틀려도 실패 횟수가 저장된다")
  void getFailuresAreRecorded() {
    assertError(() -> myTicketService.get(page.getSlug(), WRONG), BookingErrorCode.LOOKUP_FAILED);

    assertThat(reload().getLookupFailedCount()).isEqualTo(1);
  }

  @Test
  @DisplayName("잠긴 뒤에는 맞는 비밀번호로도 조회할 수 없다")
  void lockedRejectsRightPassword() {
    for (int i = 0; i < 5; i++) {
      try {
        myTicketService.get(page.getSlug(), WRONG);
      } catch (BusinessException ignored) {
        // 5번 틀려 잠근다
      }
    }

    assertError(() -> myTicketService.get(page.getSlug(), RIGHT), BookingErrorCode.LOOKUP_LOCKED);
  }
}
