package com.ject.highfive.entry.service;

import com.ject.highfive.booking.entity.Booking;
import com.ject.highfive.booking.entity.BookingStatus;
import com.ject.highfive.booking.entity.Ticket;
import com.ject.highfive.booking.exception.BookingErrorCode;
import com.ject.highfive.booking.repository.BookingRepository;
import com.ject.highfive.booking.repository.TicketRepository;
import com.ject.highfive.concert.exception.ConcertErrorCode;
import com.ject.highfive.concert.repository.ConcertRepository;
import com.ject.highfive.concert.service.ConcertPermissionChecker;
import com.ject.highfive.entry.dto.EntryResponse;
import com.ject.highfive.entry.dto.EntryScanRequest;
import com.ject.highfive.entry.dto.EntrySearchResponse;
import com.ject.highfive.entry.dto.EntryStatusResponse;
import com.ject.highfive.entry.exception.EntryErrorCode;
import com.ject.highfive.global.exception.BusinessException;
import com.ject.highfive.ticket.dto.ConcertSnapshot;
import com.ject.highfive.ticket.entity.TicketPage;
import com.ject.highfive.ticket.exception.TicketErrorCode;
import com.ject.highfive.ticket.repository.TicketPageRepository;
import com.ject.highfive.ticket.service.ConcertSnapshotMapper;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

// 현장 입장: QR 스캔(#45), 이름 검색(#46), 입장 현황(#47). 참여 팀 멤버 모두 할 수 있다
@Service
@Transactional
@RequiredArgsConstructor
public class EntryService {

  private final ConcertRepository concertRepository;
  private final TicketPageRepository ticketPageRepository;
  private final BookingRepository bookingRepository;
  private final TicketRepository ticketRepository;
  private final ConcertPermissionChecker concertPermissionChecker;
  private final ConcertSnapshotMapper concertSnapshotMapper;
  private final Clock clock;

  // 스캔 1번에 1명 입장 (#45). 검사 순서: 모르는 QR → 다른 공연 → 입금 대기·취소 → 이미 입장
  public EntryResponse scan(Long concertId, Long userId, EntryScanRequest request) {
    TicketPage page = lockedPage(concertId, userId);
    Ticket ticket =
        ticketRepository
            .findByQrToken(request.qrToken())
            .orElseThrow(() -> new BusinessException(EntryErrorCode.INVALID_QR));
    Booking booking =
        bookingRepository
            .findById(ticket.getBookingId())
            .orElseThrow(() -> new BusinessException(EntryErrorCode.INVALID_QR));
    // 다시 만들기(#34) 전 페이지의 QR도 지금 페이지의 QR이 아니라 다른 공연 QR로 본다
    if (!booking.getTicketPageId().equals(page.getId())) {
      throw new BusinessException(EntryErrorCode.OTHER_CONCERT_QR);
    }
    if (!booking.hasTickets()) {
      throw new BusinessException(EntryErrorCode.NOT_ENTERABLE);
    }
    if (ticket.isEntered()) {
      throw new BusinessException(EntryErrorCode.ALREADY_ENTERED);
    }
    return enter(page, booking, ticket, userId);
  }

  // 이름 검색 (#46): 입금자명 일부로 찾고, 상태와 관계없이 모두 보여 준다
  @Transactional(readOnly = true)
  public EntrySearchResponse search(Long concertId, Long userId, String depositorName) {
    checkMember(concertId, userId);
    TicketPage page =
        ticketPageRepository
            .findByConcertIdAndDeactivatedAtIsNull(concertId)
            .orElseThrow(() -> new BusinessException(TicketErrorCode.TICKET_PAGE_NOT_FOUND));
    if (depositorName == null || depositorName.isBlank()) {
      return new EntrySearchResponse(List.of());
    }
    List<Booking> bookings = bookingRepository.search(page.getId(), null, depositorName.strip());
    if (bookings.isEmpty()) {
      return new EntrySearchResponse(List.of());
    }
    return EntrySearchResponse.of(bookings, remainingCounts(bookings), bandNames(page));
  }

  // 이름 검색 입장 (#46): 고른 신청에서 아직 입장하지 않은 1명을 입장시킨다
  public EntryResponse enterByBooking(Long concertId, Long userId, Long bookingId) {
    TicketPage page = lockedPage(concertId, userId);
    Booking booking =
        bookingRepository
            .findById(bookingId)
            .filter(found -> found.getTicketPageId().equals(page.getId()))
            .orElseThrow(() -> new BusinessException(BookingErrorCode.BOOKING_NOT_FOUND));
    if (!booking.hasTickets()) {
      throw new BusinessException(EntryErrorCode.NOT_ENTERABLE);
    }
    Ticket ticket =
        ticketRepository.findByBookingIdOrderByIdAsc(booking.getId()).stream()
            .filter(found -> !found.isEntered())
            .findFirst()
            .orElseThrow(() -> new BusinessException(EntryErrorCode.ALL_ENTERED));
    return enter(page, booking, ticket, userId);
  }

  private EntryResponse enter(TicketPage page, Booking booking, Ticket ticket, Long userId) {
    LocalDateTime now = LocalDateTime.now(clock);
    ticket.enter(userId, now);
    booking.enter(userId, now);
    List<Ticket> tickets = ticketRepository.findByBookingIdOrderByIdAsc(booking.getId());
    int remainingCount = (int) tickets.stream().filter(found -> !found.isEntered()).count();
    return EntryResponse.of(
        booking, remainingCount, bandNames(page).get(booking.getInvitedBandId()), now);
  }

  // 같은 QR을 동시에 스캔해도 1번만 처리되고, 관객 취소·확인 취소와도 겹치지 않게 페이지 행 락
  private TicketPage lockedPage(Long concertId, Long userId) {
    checkMember(concertId, userId);
    return ticketPageRepository
        .findForUpdateByConcertIdAndDeactivatedAtIsNull(concertId)
        .orElseThrow(() -> new BusinessException(TicketErrorCode.TICKET_PAGE_NOT_FOUND));
  }

  private void checkMember(Long concertId, Long userId) {
    concertRepository
        .findWithoutLockByIdAndDeletedAtIsNull(concertId)
        .orElseThrow(() -> new BusinessException(ConcertErrorCode.CONCERT_NOT_FOUND));
    concertPermissionChecker.checkParticipant(concertId, userId);
  }

  // 신청별 아직 입장하지 않은 QR 수. 검색 결과의 QR을 한 번에 읽는다
  private Map<Long, Long> remainingCounts(List<Booking> bookings) {
    List<Long> bookingIds = bookings.stream().map(Booking::getId).toList();
    return ticketRepository.findByBookingIdIn(bookingIds).stream()
        .filter(ticket -> !ticket.isEntered())
        .collect(Collectors.groupingBy(Ticket::getBookingId, Collectors.counting()));
  }

  // 초대 밴드 이름은 페이지를 만들 때 찍어 둔 출연 팀에서 찾는다. 선택 안함(null)은 이름이 없다
  private Map<Long, String> bandNames(TicketPage page) {
    return concertSnapshotMapper.read(page.getConcertSnapshot()).teams().stream()
        .collect(
            Collectors.toMap(
                ConcertSnapshot.Team::bandId, ConcertSnapshot.Team::bandName, (a, b) -> a));
  }

  // 입장 현황 (#47): 입금 확인 인원 대비 입장 인원. 화면이 주기적으로 다시 불러 갱신한다
  @Transactional(readOnly = true)
  public EntryStatusResponse status(Long concertId, Long userId) {
    checkMember(concertId, userId);
    TicketPage page =
        ticketPageRepository
            .findByConcertIdAndDeactivatedAtIsNull(concertId)
            .orElseThrow(() -> new BusinessException(TicketErrorCode.TICKET_PAGE_NOT_FOUND));
    long confirmedCount =
        bookingRepository.sumQuantityByStatusIn(
            page.getId(), List.of(BookingStatus.PAID, BookingStatus.ENTERED));
    long enteredCount = ticketRepository.countEnteredByTicketPageId(page.getId());
    return EntryStatusResponse.of((int) confirmedCount, (int) enteredCount, page.getSalesLimit());
  }
}
