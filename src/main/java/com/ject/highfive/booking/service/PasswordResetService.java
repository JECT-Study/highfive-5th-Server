package com.ject.highfive.booking.service;

import com.ject.highfive.booking.dto.PasswordResetCodeRequest;
import com.ject.highfive.booking.dto.PasswordResetCodeResponse;
import com.ject.highfive.booking.dto.PasswordResetRequest;
import com.ject.highfive.booking.dto.PasswordResetVerifyRequest;
import com.ject.highfive.booking.dto.PasswordResetVerifyResponse;
import com.ject.highfive.booking.entity.Booking;
import com.ject.highfive.booking.entity.BookingPhoneVerification;
import com.ject.highfive.booking.exception.BookingErrorCode;
import com.ject.highfive.booking.repository.BookingPhoneVerificationRepository;
import com.ject.highfive.booking.repository.BookingRepository;
import com.ject.highfive.global.exception.BusinessException;
import com.ject.highfive.global.sms.SmsSendException;
import com.ject.highfive.global.sms.SmsSender;
import com.ject.highfive.ticket.entity.TicketPage;
import com.ject.highfive.ticket.exception.TicketErrorCode;
import com.ject.highfive.ticket.repository.TicketPageRepository;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

// 비밀번호 분실 (#39): 인증번호 받기 → 확인 → 새 비밀번호. 로그인 없이 신청 링크에서 한다.
// 비밀번호는 내 티켓 조회(#38)와 같은 기준인 그 번호의 가장 최근 신청 것을 바꾼다
@Service
@Transactional
@RequiredArgsConstructor
public class PasswordResetService {

  private static final SecureRandom RANDOM = new SecureRandom();
  private static final int DAILY_LIMIT = 5;

  private final TicketPageRepository ticketPageRepository;
  private final BookingRepository bookingRepository;
  private final BookingPhoneVerificationRepository verificationRepository;
  private final SmsSender smsSender;
  private final PasswordEncoder passwordEncoder;
  private final Clock clock;

  // 검사 순서: 신청 내역 없음(404) → 3번 실패 잠금(429) → 1분 안 재발송(429) → 하루 5번 초과(429)
  public PasswordResetCodeResponse sendCode(String slug, PasswordResetCodeRequest request) {
    TicketPage page = page(slug);
    String phone = request.normalizedPhone();
    if (bookingRepository
        .findFirstByTicketPageIdAndPhoneOrderByIdDesc(page.getId(), phone)
        .isEmpty()) {
      throw new BusinessException(BookingErrorCode.NO_BOOKING_FOR_PHONE);
    }
    LocalDateTime now = LocalDateTime.now(clock);
    Optional<BookingPhoneVerification> latest =
        verificationRepository.findFirstByTicketPageIdAndPhoneOrderByIdDesc(page.getId(), phone);
    // 3번 틀려 잠긴 동안은 새 인증번호도 주지 않는다
    if (latest.filter(verification -> verification.isLocked(now)).isPresent()) {
      throw new BusinessException(BookingErrorCode.VERIFICATION_LOCKED);
    }
    // 문자는 건마다 요금이 들고 받는 사람에게는 스팸이 되므로 같은 번호는 1분에 1번, 하루 5번까지만
    if (latest.filter(verification -> verification.isRecentlyIssued(now)).isPresent()) {
      throw new BusinessException(BookingErrorCode.RESEND_TOO_SOON);
    }
    long sentToday =
        verificationRepository.countByTicketPageIdAndPhoneAndExpiresAtAfter(
            page.getId(), phone, BookingPhoneVerification.expiresAtOf(now.minusHours(24)));
    if (sentToday >= DAILY_LIMIT) {
      throw new BusinessException(BookingErrorCode.DAILY_LIMIT_EXCEEDED);
    }

    String code = String.format("%06d", RANDOM.nextInt(1_000_000));
    BookingPhoneVerification verification =
        verificationRepository.save(BookingPhoneVerification.issue(page.getId(), phone, code, now));
    String message = "[하이파이브] 비밀번호 재설정 인증번호는 " + code + "예요. 3분 안에 입력해 주세요.";
    try {
      smsSender.send(phone, message);
    } catch (SmsSendException e) {
      // 롤백되어 방금 저장한 인증번호도 남지 않고, 발송 횟수에도 들어가지 않는다
      throw new BusinessException(BookingErrorCode.SMS_SEND_FAILED);
    }
    return new PasswordResetCodeResponse(verification.getExpiresAt());
  }

  // 틀린 횟수는 오류로 끝나도 남아야 해서 BusinessException에는 롤백하지 않는다.
  // 검사 순서: 인증번호 없음·만료(400) → 잠김(429) → 불일치(400, 3번째면 429)
  @Transactional(noRollbackFor = BusinessException.class)
  public PasswordResetVerifyResponse verify(String slug, PasswordResetVerifyRequest request) {
    TicketPage page = page(slug);
    LocalDateTime now = LocalDateTime.now(clock);
    BookingPhoneVerification verification =
        verificationRepository
            .findFirstByTicketPageIdAndPhoneOrderByIdDesc(page.getId(), request.normalizedPhone())
            .orElseThrow(() -> new BusinessException(BookingErrorCode.VERIFICATION_EXPIRED));
    if (verification.isLocked(now)) {
      throw new BusinessException(BookingErrorCode.VERIFICATION_LOCKED);
    }
    if (!verification.isUsable(now)) {
      throw new BusinessException(BookingErrorCode.VERIFICATION_EXPIRED);
    }
    if (!verification.matches(request.code())) {
      verification.fail(now);
      throw new BusinessException(
          verification.isLocked(now)
              ? BookingErrorCode.VERIFICATION_LOCKED
              : BookingErrorCode.VERIFICATION_MISMATCH);
    }
    return new PasswordResetVerifyResponse(verification.verify(now));
  }

  // 재설정하면 이전 비밀번호로는 조회할 수 없다 (#39 비고)
  public void reset(String slug, PasswordResetRequest request) {
    if (!request.passwordConfirmed()) {
      throw new BusinessException(BookingErrorCode.PASSWORD_MISMATCH);
    }
    TicketPage page = page(slug);
    LocalDateTime now = LocalDateTime.now(clock);
    BookingPhoneVerification verification =
        verificationRepository
            .findByResetToken(request.resetToken())
            .filter(found -> found.getTicketPageId().equals(page.getId()))
            .filter(found -> found.canReset(now))
            .orElseThrow(() -> new BusinessException(BookingErrorCode.RESET_EXPIRED));
    Booking booking =
        bookingRepository
            .findFirstByTicketPageIdAndPhoneOrderByIdDesc(page.getId(), verification.getPhone())
            .orElseThrow(() -> new BusinessException(BookingErrorCode.NO_BOOKING_FOR_PHONE));

    booking.changePassword(passwordEncoder.encode(request.password()));
    // SMS로 본인 인증을 했으니 비밀번호 실패 잠금도 푼다
    booking.clearLookupFailures();
    verification.use(now);
  }

  private TicketPage page(String slug) {
    return ticketPageRepository
        .findBySlugAndDeactivatedAtIsNull(slug)
        .orElseThrow(() -> new BusinessException(TicketErrorCode.TICKET_PAGE_NOT_FOUND));
  }
}
