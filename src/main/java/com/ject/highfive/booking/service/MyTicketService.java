package com.ject.highfive.booking.service;

import com.ject.highfive.booking.dto.MyTicketRequest;
import com.ject.highfive.booking.dto.MyTicketResponse;
import com.ject.highfive.booking.entity.Booking;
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
import lombok.RequiredArgsConstructor;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

// 관객 내 티켓 조회 (#38). 로그인이 없어 요청마다 번호와 비밀번호로 확인한다
@Service
@Transactional(readOnly = true)
@RequiredArgsConstructor
public class MyTicketService {

  private final TicketPageRepository ticketPageRepository;
  private final BookingRepository bookingRepository;
  private final TicketRepository ticketRepository;
  private final ConcertSnapshotMapper concertSnapshotMapper;
  private final PasswordEncoder passwordEncoder;
  private final Clock clock;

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

  // 신청이 없으면 "예매 기록이 없어요", 비밀번호가 틀리면 "번호 또는 비밀번호가 맞지 않아요"
  private Booking authenticate(TicketPage page, MyTicketRequest request) {
    Booking booking =
        bookingRepository
            .findFirstByTicketPageIdAndPhoneOrderByIdDesc(page.getId(), request.normalizedPhone())
            .orElseThrow(() -> new BusinessException(BookingErrorCode.BOOKING_NOT_FOUND));
    if (!passwordEncoder.matches(request.password(), booking.getPasswordHash())) {
      throw new BusinessException(BookingErrorCode.LOOKUP_FAILED);
    }
    return booking;
  }
}
