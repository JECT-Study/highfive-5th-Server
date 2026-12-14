package com.ject.highfive.booking.service;

import com.ject.highfive.booking.entity.Booking;
import com.ject.highfive.booking.repository.BookingRepository;
import java.time.LocalDateTime;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

// 내 티켓 비밀번호 실패 횟수를 새 트랜잭션으로 저장한다.
// 조회는 읽기 전용 트랜잭션이라 저장되지 않고, 취소는 틀리면 예외로 롤백돼 횟수가 사라지기 때문이다
@Component
@RequiredArgsConstructor
class BookingLookupAttemptRecorder {

  private final BookingRepository bookingRepository;

  // 이번 실패로 잠기면 true
  @Transactional(propagation = Propagation.REQUIRES_NEW)
  public boolean recordFailure(Long bookingId, LocalDateTime now) {
    return bookingRepository
        .findForUpdateById(bookingId)
        .map(booking -> booking.failLookup(now))
        .orElse(false);
  }

  @Transactional(propagation = Propagation.REQUIRES_NEW)
  public void clearFailures(Long bookingId) {
    bookingRepository.findForUpdateById(bookingId).ifPresent(Booking::clearLookupFailures);
  }
}
