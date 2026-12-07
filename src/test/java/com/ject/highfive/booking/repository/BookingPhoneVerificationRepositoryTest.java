package com.ject.highfive.booking.repository;

import static org.assertj.core.api.Assertions.assertThat;

import com.ject.highfive.band.repository.BandRepository;
import com.ject.highfive.booking.entity.BookingPhoneVerification;
import com.ject.highfive.concert.repository.ConcertRepository;
import com.ject.highfive.support.BandFixture;
import com.ject.highfive.support.ConcertFixture;
import com.ject.highfive.support.MySqlRepositoryTest;
import com.ject.highfive.support.TicketPageFixture;
import com.ject.highfive.ticket.repository.TicketPageRepository;
import java.time.LocalDateTime;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

@MySqlRepositoryTest
class BookingPhoneVerificationRepositoryTest {

  private static final LocalDateTime NOW = LocalDateTime.of(2026, 1, 10, 12, 0);

  @Autowired BookingPhoneVerificationRepository verificationRepository;
  @Autowired TicketPageRepository ticketPageRepository;
  @Autowired ConcertRepository concertRepository;
  @Autowired BandRepository bandRepository;

  private Long ticketPageId;

  @BeforeEach
  void savePage() {
    Long host = bandRepository.saveAndFlush(BandFixture.band()).getId();
    Long concertId = concertRepository.saveAndFlush(ConcertFixture.concert(host)).getId();
    ticketPageId =
        ticketPageRepository.saveAndFlush(TicketPageFixture.ticketPage(concertId)).getId();
  }

  @Test
  @DisplayName("같은 번호의 가장 최근 인증번호를 찾는다")
  void findsLatest() {
    verificationRepository.saveAndFlush(
        BookingPhoneVerification.issue(ticketPageId, "01012345678", "111111", NOW));
    verificationRepository.saveAndFlush(
        BookingPhoneVerification.issue(ticketPageId, "01012345678", "222222", NOW));

    assertThat(
            verificationRepository.findFirstByTicketPageIdAndPhoneOrderByIdDesc(
                ticketPageId, "01012345678"))
        .get()
        .extracting(BookingPhoneVerification::getCode)
        .isEqualTo("222222");
  }

  @Test
  @DisplayName("재설정 토큰으로 인증을 찾는다")
  void findsByResetToken() {
    BookingPhoneVerification verification =
        BookingPhoneVerification.issue(ticketPageId, "01012345678", "111111", NOW);
    String token = verification.verify(NOW);
    verificationRepository.saveAndFlush(verification);

    assertThat(verificationRepository.findByResetToken(token)).isPresent();
    assertThat(verificationRepository.findByResetToken("unknown")).isEmpty();
  }

  @Test
  @DisplayName("기준 시각 이후에 보낸 인증번호 수를 센다")
  void countsIssuedSince() {
    verificationRepository.saveAndFlush(
        BookingPhoneVerification.issue(ticketPageId, "01012345678", "111111", NOW.minusHours(25)));
    verificationRepository.saveAndFlush(
        BookingPhoneVerification.issue(ticketPageId, "01012345678", "222222", NOW.minusHours(1)));
    verificationRepository.saveAndFlush(
        BookingPhoneVerification.issue(ticketPageId, "01099998888", "333333", NOW));

    assertThat(
            verificationRepository.countByTicketPageIdAndPhoneAndExpiresAtAfter(
                ticketPageId,
                "01012345678",
                BookingPhoneVerification.expiresAtOf(NOW.minusHours(24))))
        .isEqualTo(1);
  }
}
