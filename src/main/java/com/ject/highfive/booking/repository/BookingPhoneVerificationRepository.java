package com.ject.highfive.booking.repository;

import com.ject.highfive.booking.entity.BookingPhoneVerification;
import java.time.LocalDateTime;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface BookingPhoneVerificationRepository
    extends JpaRepository<BookingPhoneVerification, Long> {

  // 가장 최근에 보낸 인증번호. 다시 받으면 이전 인증번호는 쓰지 않는다
  Optional<BookingPhoneVerification> findFirstByTicketPageIdAndPhoneOrderByIdDesc(
      Long ticketPageId, String phone);

  Optional<BookingPhoneVerification> findByResetToken(String resetToken);

  // 하루 발송 횟수 (#39). expiresAt이 기준값보다 뒤면 기준 시각 이후에 보낸 것이다
  long countByTicketPageIdAndPhoneAndExpiresAtAfter(
      Long ticketPageId, String phone, LocalDateTime expiresAt);

  // 개인정보 파기 (#56): 한 페이지의 인증 기록 전체
  void deleteByTicketPageId(Long ticketPageId);
}
