package com.ject.highfive.booking.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.willThrow;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import com.ject.highfive.booking.dto.PasswordResetCodeRequest;
import com.ject.highfive.booking.dto.PasswordResetRequest;
import com.ject.highfive.booking.dto.PasswordResetVerifyRequest;
import com.ject.highfive.booking.entity.Booking;
import com.ject.highfive.booking.entity.BookingPhoneVerification;
import com.ject.highfive.booking.exception.BookingErrorCode;
import com.ject.highfive.booking.repository.BookingPhoneVerificationRepository;
import com.ject.highfive.booking.repository.BookingRepository;
import com.ject.highfive.global.exception.BusinessException;
import com.ject.highfive.global.sms.SmsSendException;
import com.ject.highfive.global.sms.SmsSender;
import com.ject.highfive.support.BookingFixture;
import com.ject.highfive.support.TestClock;
import com.ject.highfive.support.TicketPageFixture;
import com.ject.highfive.ticket.entity.TicketPage;
import com.ject.highfive.ticket.repository.TicketPageRepository;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.util.ReflectionTestUtils;

@ExtendWith(MockitoExtension.class)
class PasswordResetServiceTest {

  private static final String SLUG = "abc";
  private static final String PHONE = "01012345678";

  @Mock TicketPageRepository ticketPageRepository;
  @Mock BookingRepository bookingRepository;
  @Mock BookingPhoneVerificationRepository verificationRepository;
  @Mock SmsSender smsSender;
  @Mock PasswordEncoder passwordEncoder;
  @Spy Clock clock = TestClock.fixed();
  @InjectMocks PasswordResetService service;

  private LocalDateTime now;

  @BeforeEach
  void setUp() {
    now = LocalDateTime.now(clock);
    TicketPage page = TicketPageFixture.ticketPage(1L);
    ReflectionTestUtils.setField(page, "id", 1L);
    // 비밀번호 확인 불일치 테스트는 페이지를 찾기 전에 끝나서 이 준비를 쓰지 않는다
    lenient()
        .when(ticketPageRepository.findBySlugAndDeactivatedAtIsNull(SLUG))
        .thenReturn(Optional.of(page));
  }

  private void givenLatestVerification(BookingPhoneVerification verification) {
    given(verificationRepository.findFirstByTicketPageIdAndPhoneOrderByIdDesc(1L, PHONE))
        .willReturn(Optional.of(verification));
  }

  private PasswordResetVerifyRequest verifyRequest(String code) {
    return new PasswordResetVerifyRequest("010-1234-5678", code);
  }

  @Test
  @DisplayName("신청 내역이 있으면 인증번호를 저장하고 문자로 보낸다")
  void sendsCode() {
    given(bookingRepository.findFirstByTicketPageIdAndPhoneOrderByIdDesc(1L, PHONE))
        .willReturn(Optional.of(BookingFixture.booking(1L, PHONE)));
    given(verificationRepository.findFirstByTicketPageIdAndPhoneOrderByIdDesc(1L, PHONE))
        .willReturn(Optional.empty());
    given(verificationRepository.save(any())).willAnswer(inv -> inv.getArgument(0));

    service.sendCode(SLUG, new PasswordResetCodeRequest("010-1234-5678"));

    ArgumentCaptor<BookingPhoneVerification> saved =
        ArgumentCaptor.forClass(BookingPhoneVerification.class);
    verify(verificationRepository).save(saved.capture());
    assertThat(saved.getValue().getCode()).matches("[0-9]{6}");
    verify(smsSender).send(eq(PHONE), contains(saved.getValue().getCode()));
  }

  @Test
  @DisplayName("신청 내역이 없는 번호면 BOOKING_014")
  void noBookingForPhone() {
    given(bookingRepository.findFirstByTicketPageIdAndPhoneOrderByIdDesc(1L, PHONE))
        .willReturn(Optional.empty());

    assertThatThrownBy(() -> service.sendCode(SLUG, new PasswordResetCodeRequest("010-1234-5678")))
        .isInstanceOf(BusinessException.class)
        .extracting("errorCode")
        .isEqualTo(BookingErrorCode.NO_BOOKING_FOR_PHONE);
    verify(smsSender, never()).send(any(), any());
  }

  @Test
  @DisplayName("잠긴 동안은 새 인증번호도 주지 않는다")
  void lockedCannotResend() {
    given(bookingRepository.findFirstByTicketPageIdAndPhoneOrderByIdDesc(1L, PHONE))
        .willReturn(Optional.of(BookingFixture.booking(1L, PHONE)));
    BookingPhoneVerification locked = BookingPhoneVerification.issue(1L, PHONE, "123456", now);
    locked.fail(now);
    locked.fail(now);
    locked.fail(now);
    givenLatestVerification(locked);

    assertThatThrownBy(() -> service.sendCode(SLUG, new PasswordResetCodeRequest("010-1234-5678")))
        .isInstanceOf(BusinessException.class)
        .extracting("errorCode")
        .isEqualTo(BookingErrorCode.VERIFICATION_LOCKED);
  }

  @Test
  @DisplayName("인증번호가 맞으면 재설정 토큰을 준다")
  void verifiesCode() {
    givenLatestVerification(BookingPhoneVerification.issue(1L, PHONE, "123456", now));

    assertThat(service.verify(SLUG, verifyRequest("123456")).resetToken()).hasSize(32);
  }

  @Test
  @DisplayName("틀리면 실패 횟수를 늘리고, 3번째에는 잠금 오류를 준다")
  void countsFailures() {
    BookingPhoneVerification verification =
        BookingPhoneVerification.issue(1L, PHONE, "123456", now);
    givenLatestVerification(verification);

    assertThatThrownBy(() -> service.verify(SLUG, verifyRequest("000000")))
        .extracting("errorCode")
        .isEqualTo(BookingErrorCode.VERIFICATION_MISMATCH);
    assertThatThrownBy(() -> service.verify(SLUG, verifyRequest("000000")))
        .extracting("errorCode")
        .isEqualTo(BookingErrorCode.VERIFICATION_MISMATCH);
    assertThatThrownBy(() -> service.verify(SLUG, verifyRequest("000000")))
        .extracting("errorCode")
        .isEqualTo(BookingErrorCode.VERIFICATION_LOCKED);
    assertThat(verification.getFailedCount()).isEqualTo(3);
  }

  @Test
  @DisplayName("3분이 지난 인증번호는 BOOKING_015")
  void expiredCode() {
    givenLatestVerification(
        BookingPhoneVerification.issue(1L, PHONE, "123456", now.minusMinutes(3)));

    assertThatThrownBy(() -> service.verify(SLUG, verifyRequest("123456")))
        .extracting("errorCode")
        .isEqualTo(BookingErrorCode.VERIFICATION_EXPIRED);
  }

  @Test
  @DisplayName("재설정 토큰으로 가장 최근 신청의 비밀번호를 바꾸고 토큰은 다시 못 쓴다")
  void resetsPassword() {
    BookingPhoneVerification verification =
        BookingPhoneVerification.issue(1L, PHONE, "123456", now);
    String token = verification.verify(now);
    given(verificationRepository.findByResetToken(token)).willReturn(Optional.of(verification));
    Booking booking = BookingFixture.booking(1L, PHONE);
    given(bookingRepository.findFirstByTicketPageIdAndPhoneOrderByIdDesc(1L, PHONE))
        .willReturn(Optional.of(booking));
    given(passwordEncoder.encode("5678")).willReturn("new-hash");

    service.reset(SLUG, new PasswordResetRequest(token, "5678", "5678"));

    assertThat(booking.getPasswordHash()).isEqualTo("new-hash");
    assertThat(verification.canReset(now)).isFalse();
  }

  @Test
  @DisplayName("인증 후 10분이 지난 토큰은 BOOKING_018")
  void expiredResetToken() {
    BookingPhoneVerification verification =
        BookingPhoneVerification.issue(1L, PHONE, "123456", now.minusMinutes(11));
    String token = verification.verify(now.minusMinutes(10));
    given(verificationRepository.findByResetToken(token)).willReturn(Optional.of(verification));

    assertThatThrownBy(() -> service.reset(SLUG, new PasswordResetRequest(token, "5678", "5678")))
        .extracting("errorCode")
        .isEqualTo(BookingErrorCode.RESET_EXPIRED);
  }

  @Test
  @DisplayName("새 비밀번호 확인이 다르면 BOOKING_004")
  void passwordConfirmMismatch() {
    assertThatThrownBy(() -> service.reset(SLUG, new PasswordResetRequest("t", "5678", "1234")))
        .extracting("errorCode")
        .isEqualTo(BookingErrorCode.PASSWORD_MISMATCH);
  }

  @Test
  @DisplayName("문자를 보내지 못하면 BOOKING_019")
  void smsSendFailed() {
    given(bookingRepository.findFirstByTicketPageIdAndPhoneOrderByIdDesc(1L, PHONE))
        .willReturn(Optional.of(BookingFixture.booking(1L, PHONE)));
    given(verificationRepository.findFirstByTicketPageIdAndPhoneOrderByIdDesc(1L, PHONE))
        .willReturn(Optional.empty());
    given(verificationRepository.save(any())).willAnswer(inv -> inv.getArgument(0));
    willThrow(new SmsSendException("실패")).given(smsSender).send(any(), any());

    assertThatThrownBy(() -> service.sendCode(SLUG, new PasswordResetCodeRequest("010-1234-5678")))
        .isInstanceOf(BusinessException.class)
        .extracting("errorCode")
        .isEqualTo(BookingErrorCode.SMS_SEND_FAILED);
  }

  @Test
  @DisplayName("1분 안에 다시 받으면 BOOKING_020")
  void resendTooSoon() {
    given(bookingRepository.findFirstByTicketPageIdAndPhoneOrderByIdDesc(1L, PHONE))
        .willReturn(Optional.of(BookingFixture.booking(1L, PHONE)));
    givenLatestVerification(
        BookingPhoneVerification.issue(1L, PHONE, "123456", now.minusSeconds(30)));

    assertThatThrownBy(() -> service.sendCode(SLUG, new PasswordResetCodeRequest("010-1234-5678")))
        .extracting("errorCode")
        .isEqualTo(BookingErrorCode.RESEND_TOO_SOON);
    verify(smsSender, never()).send(any(), any());
  }

  @Test
  @DisplayName("하루 5번을 다 받았으면 BOOKING_021")
  void dailyLimitExceeded() {
    given(bookingRepository.findFirstByTicketPageIdAndPhoneOrderByIdDesc(1L, PHONE))
        .willReturn(Optional.of(BookingFixture.booking(1L, PHONE)));
    givenLatestVerification(
        BookingPhoneVerification.issue(1L, PHONE, "123456", now.minusMinutes(5)));
    given(verificationRepository.countByTicketPageIdAndPhoneAndExpiresAtAfter(any(), any(), any()))
        .willReturn(5L);

    assertThatThrownBy(() -> service.sendCode(SLUG, new PasswordResetCodeRequest("010-1234-5678")))
        .extracting("errorCode")
        .isEqualTo(BookingErrorCode.DAILY_LIMIT_EXCEEDED);
    verify(smsSender, never()).send(any(), any());
  }
}
