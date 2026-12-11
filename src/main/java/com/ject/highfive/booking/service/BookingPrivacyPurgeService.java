package com.ject.highfive.booking.service;

import com.ject.highfive.booking.entity.Booking;
import com.ject.highfive.booking.entity.BookingRecord;
import com.ject.highfive.booking.entity.Ticket;
import com.ject.highfive.booking.repository.BookingPhoneVerificationRepository;
import com.ject.highfive.booking.repository.BookingRecordRepository;
import com.ject.highfive.booking.repository.BookingRepository;
import com.ject.highfive.booking.repository.TicketRepository;
import com.ject.highfive.ticket.entity.TicketPage;
import com.ject.highfive.ticket.repository.TicketPageRepository;
import com.ject.highfive.ticket.repository.TicketPageRepository.PurgeTarget;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

// 관객 개인정보 파기 (#56, 약관 제32조 ⑤⑥). 공연 종료 후 6개월이 지나면 거래 기록을 떼어 보관하고
// 신청·QR·인증 기록을 지운다. 티켓 페이지는 계좌·문의처만 지우고 남긴다
@Service
@RequiredArgsConstructor
public class BookingPrivacyPurgeService {

  private static final int RETENTION_MONTHS = 6;

  private final TicketPageRepository ticketPageRepository;
  private final BookingRepository bookingRepository;
  private final TicketRepository ticketRepository;
  private final BookingPhoneVerificationRepository verificationRepository;
  private final BookingRecordRepository bookingRecordRepository;
  private final Clock clock;

  // 공연 날짜 + 6개월이 오늘보다 앞선 페이지 (공연 날짜로 계산, 약관 제32조 ⑤)
  @Transactional(readOnly = true)
  public List<PurgeTarget> findTargets() {
    return ticketPageRepository.findPurgeTargets(
        LocalDate.now(clock).minusMonths(RETENTION_MONTHS));
  }

  // 페이지 하나를 한 트랜잭션으로 처리한다. 보관에 실패하면 삭제도 되돌아가 거래 기록 없이 지워지지 않는다.
  // 파기한 신청 수를 돌려준다
  @Transactional
  public int purge(PurgeTarget target) {
    TicketPage page = ticketPageRepository.findById(target.getTicketPageId()).orElse(null);
    if (page == null || page.isPersonalInfoPurged()) {
      return 0;
    }
    List<Booking> bookings = bookingRepository.findByTicketPageId(page.getId());
    List<Ticket> tickets =
        bookings.isEmpty()
            ? List.of()
            : ticketRepository.findByBookingIdIn(bookings.stream().map(Booking::getId).toList());
    Map<Long, List<Ticket>> ticketsByBooking =
        tickets.stream().collect(Collectors.groupingBy(Ticket::getBookingId));

    bookingRecordRepository.saveAll(
        bookings.stream()
            .flatMap(
                booking ->
                    BookingRecord.archive(
                        booking,
                        target.getConcertId(),
                        ticketsByBooking.getOrDefault(booking.getId(), List.of()),
                        target.getPerformDate())
                        .stream())
            .toList());

    // 외래 키 순서: 인증 기록·QR → 신청
    verificationRepository.deleteByTicketPageId(page.getId());
    ticketRepository.deleteAll(tickets);
    bookingRepository.deleteAll(bookings);
    page.purgePersonalInfo(LocalDateTime.now(clock));
    return bookings.size();
  }

  // 보관 기한이 지난 거래 기록을 지운다 (약관 제37조). 지운 행 수를 돌려준다
  @Transactional
  public int deleteExpiredRecords() {
    return bookingRecordRepository.deleteExpired(LocalDate.now(clock));
  }
}
