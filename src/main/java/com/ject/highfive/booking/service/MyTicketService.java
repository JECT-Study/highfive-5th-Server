package com.ject.highfive.booking.service;

import com.ject.highfive.booking.dto.MyTicketCancelAction;
import com.ject.highfive.booking.dto.MyTicketRequest;
import com.ject.highfive.booking.dto.MyTicketResponse;
import com.ject.highfive.booking.entity.Booking;
import com.ject.highfive.booking.entity.Ticket;
import com.ject.highfive.booking.event.BookingCanceledEvent;
import com.ject.highfive.booking.exception.BookingErrorCode;
import com.ject.highfive.booking.repository.BookingRepository;
import com.ject.highfive.booking.repository.TicketRepository;
import com.ject.highfive.global.exception.BusinessException;
import com.ject.highfive.ticket.entity.TicketPage;
import com.ject.highfive.ticket.exception.TicketErrorCode;
import com.ject.highfive.ticket.repository.TicketPageRepository;
import com.ject.highfive.ticket.service.ConcertSnapshotMapper;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

// 관객 내 티켓 조회(#38)와 취소(#42). 로그인이 없어 요청마다 번호와 비밀번호로 확인한다
@Service
@Transactional(readOnly = true)
@RequiredArgsConstructor
@Slf4j
public class MyTicketService {

  private final TicketPageRepository ticketPageRepository;
  private final BookingRepository bookingRepository;
  private final TicketRepository ticketRepository;
  private final ConcertSnapshotMapper concertSnapshotMapper;
  private final PasswordEncoder passwordEncoder;
  private final Clock clock;
  private final ApplicationEventPublisher eventPublisher;
  private final BookingLookupAttemptRecorder lookupAttemptRecorder;

  public MyTicketResponse get(String slug, MyTicketRequest request) {
    TicketPage page =
        ticketPageRepository
            .findBySlugAndDeactivatedAtIsNull(slug)
            .orElseThrow(() -> new BusinessException(TicketErrorCode.TICKET_PAGE_NOT_FOUND));
    Booking booking = authenticate(page, request);
    return MyTicketResponse.of(
        booking,
        page,
        concertSnapshotMapper.read(page.getConcertSnapshot()),
        ticketRepository.findByBookingIdOrderByIdAsc(booking.getId()),
        LocalDateTime.now(clock));
  }

  // 신청이 없으면 "예매 기록이 없어요", 비밀번호가 틀리면 "번호 또는 비밀번호가 맞지 않아요".
  // 5번 틀리면 30분 동안 맞는 비밀번호도 막는다
  private Booking authenticate(TicketPage page, MyTicketRequest request) {
    Booking booking =
        bookingRepository
            .findFirstByTicketPageIdAndPhoneOrderByIdDesc(page.getId(), request.normalizedPhone())
            .orElseThrow(() -> new BusinessException(BookingErrorCode.BOOKING_NOT_FOUND));
    LocalDateTime now = LocalDateTime.now(clock);
    if (booking.isLookupLocked(now)) {
      throw new BusinessException(BookingErrorCode.LOOKUP_LOCKED);
    }
    if (!passwordEncoder.matches(request.password(), booking.getPasswordHash())) {
      boolean locked = lookupAttemptRecorder.recordFailure(booking.getId(), now);
      throw new BusinessException(
          locked ? BookingErrorCode.LOOKUP_LOCKED : BookingErrorCode.LOOKUP_FAILED);
    }
    if (booking.getLookupFailedCount() > 0) {
      lookupAttemptRecorder.clearFailures(booking.getId());
      // 취소는 이 엔티티를 다시 저장하므로, 옛 횟수로 덮어쓰지 않게 메모리 값도 맞춘다
      booking.clearLookupFailures();
    }
    return booking;
  }

  // 관리자의 입금 확인(#41)과 동시에 일어나도 어긋나지 않게 페이지 행에 락을 건다.
  // 취소는 드물어서 비밀번호 확인(BCrypt)을 락 안에서 해도 된다
  @Transactional
  public MyTicketResponse cancel(String slug, MyTicketRequest request) {
    TicketPage page =
        ticketPageRepository
            .findForUpdateBySlugAndDeactivatedAtIsNull(slug)
            .orElseThrow(() -> new BusinessException(TicketErrorCode.TICKET_PAGE_NOT_FOUND));

    Booking booking = authenticate(page, request);
    List<Ticket> tickets = ticketRepository.findByBookingIdOrderByIdAsc(booking.getId());

    if (MyTicketCancelAction.of(booking, tickets) == MyTicketCancelAction.NONE) {
      throw new BusinessException(BookingErrorCode.CANNOT_CANCEL);
    }

    LocalDateTime now = LocalDateTime.now(clock);
    if (now.isAfter(page.getCancelDeadline())) {
      throw new BusinessException(BookingErrorCode.CANCEL_DEADLINE_PASSED);
    }

    // 상태가 취소가 되면 QR은 응답에서 빠지고, 남은 수량은 취소 제외 합이라 자동으로 돌아온다
    booking.cancel(now);

    eventPublisher.publishEvent(
        new BookingCanceledEvent(booking.getId(), page.getId(), booking.getCancelState()));

    log.info("티켓 취소: bookingId={}, cancelState={}", booking.getId(), booking.getCancelState());

    return MyTicketResponse.of(
        booking, page, concertSnapshotMapper.read(page.getConcertSnapshot()), tickets, now);
  }
}
