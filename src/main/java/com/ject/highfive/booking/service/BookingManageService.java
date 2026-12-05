package com.ject.highfive.booking.service;

import com.ject.highfive.booking.dto.BookingConfirmRequest;
import com.ject.highfive.booking.dto.BookingConfirmResponse;
import com.ject.highfive.booking.dto.BookingListResponse;
import com.ject.highfive.booking.dto.BookingPhoneResponse;
import com.ject.highfive.booking.dto.SalesSummaryResponse;
import com.ject.highfive.booking.entity.Booking;
import com.ject.highfive.booking.entity.BookingStatus;
import com.ject.highfive.booking.entity.Ticket;
import com.ject.highfive.booking.exception.BookingErrorCode;
import com.ject.highfive.booking.repository.BookingRepository;
import com.ject.highfive.booking.repository.TicketRepository;
import com.ject.highfive.concert.entity.Concert;
import com.ject.highfive.concert.exception.ConcertErrorCode;
import com.ject.highfive.concert.repository.ConcertRepository;
import com.ject.highfive.concert.service.TempPermissionChecker;
import com.ject.highfive.global.exception.AuthErrorCode;
import com.ject.highfive.global.exception.BusinessException;
import com.ject.highfive.ticket.dto.ConcertSnapshot;
import com.ject.highfive.ticket.entity.TicketPage;
import com.ject.highfive.ticket.exception.TicketErrorCode;
import com.ject.highfive.ticket.repository.TicketPageRepository;
import com.ject.highfive.ticket.service.AccountOwnerReader;
import com.ject.highfive.ticket.service.ConcertSnapshotMapper;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

// 티켓관리 탭의 관객 명단(#40), 입금 확인(#41), 확인 취소·취소 완료 처리(#42), 팀별 집계(#43).
// 보기는 참여 팀 멤버 모두, 입금·취소 처리는 계좌 주인만
@Service
@Transactional(readOnly = true)
@RequiredArgsConstructor
public class BookingManageService {

  private final ConcertRepository concertRepository;
  private final TicketPageRepository ticketPageRepository;
  private final BookingRepository bookingRepository;
  private final TicketRepository ticketRepository;
  private final TempPermissionChecker tempPermissionChecker;
  private final AccountOwnerReader accountOwnerReader;
  private final ConcertSnapshotMapper concertSnapshotMapper;
  private final Clock clock;

  public BookingListResponse list(
      Long concertId, Long userId, BookingStatus status, String keyword) {
    Concert concert = concert(concertId);
    Set<Long> myBandIds = tempPermissionChecker.findParticipantBandIds(concertId, userId);
    TicketPage page = activePage(concertId);
    Long ownerUserId = accountOwnerReader.resolveOwnerUserId(page, concert.getHostBandId());

    String trimmed = keyword == null || keyword.isBlank() ? null : keyword.strip();
    List<Booking> bookings = bookingRepository.search(page.getId(), status, trimmed);
    return BookingListResponse.of(
        counts(page.getId()),
        userId.equals(ownerUserId),
        canViewPhone(userId, myBandIds, ownerUserId),
        bookings,
        bandNames(page));
  }

  // 팀별 집계 (#43). 보기는 참여 팀 멤버 모두
  public SalesSummaryResponse summary(Long concertId, Long userId) {
    concert(concertId);
    tempPermissionChecker.findParticipantBandIds(concertId, userId);
    TicketPage page = activePage(concertId);
    Map<Long, BookingRepository.BandSum> paid =
        byBand(
            bookingRepository.sumByInvitedBand(
                page.getId(), List.of(BookingStatus.PAID, BookingStatus.ENTERED)));
    Map<Long, BookingRepository.BandSum> canceled =
        byBand(
            bookingRepository.sumPaidThenCanceledByInvitedBand(
                page.getId(), BookingStatus.CANCELED));
    return SalesSummaryResponse.of(
        concertSnapshotMapper.read(page.getConcertSnapshot()).teams(), paid, canceled);
  }

  // 전체 번호 보기는 참여 팀 대표자와 계좌 주인만 (#40, #56)
  public BookingPhoneResponse getPhone(Long concertId, Long userId, Long bookingId) {
    Concert concert = concert(concertId);
    Set<Long> myBandIds = tempPermissionChecker.findParticipantBandIds(concertId, userId);
    TicketPage page = activePage(concertId);
    Long ownerUserId = accountOwnerReader.resolveOwnerUserId(page, concert.getHostBandId());
    if (!canViewPhone(userId, myBandIds, ownerUserId)) {
      throw new BusinessException(AuthErrorCode.FORBIDDEN);
    }
    return BookingPhoneResponse.from(pageBooking(page, bookingId));
  }

  // 온라인 입금 확인은 계좌 주인만, 입금 대기 건만 (#41). 일괄 확인은 하나라도 안 되면 전부 거절한다
  @Transactional
  public BookingConfirmResponse confirm(
      Long concertId, Long userId, BookingConfirmRequest request) {
    TicketPage page = ownerLockedPage(concertId, userId);
    List<Booking> bookings = pageBookings(page, request.bookingIds());
    if (bookings.stream()
        .anyMatch(booking -> booking.getStatus() != BookingStatus.PAYMENT_PENDING)) {
      throw new BusinessException(BookingErrorCode.NOT_PAYMENT_PENDING);
    }
    LocalDateTime now = LocalDateTime.now(clock);
    for (Booking booking : bookings) {
      booking.confirmPayment(userId, now);
      issueTickets(booking);
    }
    return new BookingConfirmResponse(bookings.size());
  }

  // 확인 취소 (#42): 입금 확인된 유료 건만. 1매라도 입장했으면 되돌릴 수 없다. QR은 지운다
  @Transactional
  public void revertPayment(Long concertId, Long userId, Long bookingId) {
    TicketPage page = ownerLockedPage(concertId, userId);
    Booking booking = pageBooking(page, bookingId);
    // 무료 공연은 입금 확인을 거치지 않아 되돌릴 것이 없다
    if (!booking.isRefundable()) {
      throw new BusinessException(BookingErrorCode.NOT_PAID);
    }
    List<Ticket> tickets = ticketRepository.findByBookingIdOrderByIdAsc(booking.getId());
    if (tickets.stream().anyMatch(Ticket::isEntered)) {
      throw new BusinessException(BookingErrorCode.ALREADY_ENTERED);
    }
    ticketRepository.deleteAll(tickets);
    booking.revertPayment();
  }

  // 환불 필요·입금 확인 필요 → 취소 완료 (#42). 되돌릴 수 없다
  @Transactional
  public void completeCancel(Long concertId, Long userId, Long bookingId) {
    TicketPage page = ownerLockedPage(concertId, userId);
    Booking booking = pageBooking(page, bookingId);
    if (!booking.needsCancelProcessing()) {
      throw new BusinessException(BookingErrorCode.NOT_CANCEL_PENDING);
    }
    booking.completeCancel(userId, LocalDateTime.now(clock));
  }

  // 입금 확인·확인 취소·처리 상태 변경은 계좌 주인만 (#41, #42).
  // 관객 신청·취소와 같은 신청을 동시에 바꾸지 않게 페이지 행에 락을 건다
  private TicketPage ownerLockedPage(Long concertId, Long userId) {
    Concert concert = concert(concertId);
    tempPermissionChecker.findParticipantBandIds(concertId, userId);
    TicketPage page =
        ticketPageRepository
            .findForUpdateByConcertIdAndDeactivatedAtIsNull(concertId)
            .orElseThrow(() -> new BusinessException(TicketErrorCode.TICKET_PAGE_NOT_FOUND));
    requireAccountOwner(page, concert, userId);
    return page;
  }

  // 계좌 주인이 바뀌면 이전 계좌 주인은 바로 못 한다 (#44). 읽을 때 정하는 계좌 주인과 비교한다
  private void requireAccountOwner(TicketPage page, Concert concert, Long userId) {
    Long ownerUserId = accountOwnerReader.resolveOwnerUserId(page, concert.getHostBandId());
    if (!userId.equals(ownerUserId)) {
      throw new BusinessException(AuthErrorCode.FORBIDDEN);
    }
  }

  private boolean canViewPhone(Long userId, Set<Long> myBandIds, Long ownerUserId) {
    return userId.equals(ownerUserId)
        || myBandIds.stream().anyMatch(bandId -> tempPermissionChecker.isLeader(userId, bandId));
  }

  // 신청이 없는 상태도 0으로 채운다 ("해당 상태 신청 없음" 안내)
  private Map<BookingStatus, Long> counts(Long ticketPageId) {
    Map<BookingStatus, Long> counts = new EnumMap<>(BookingStatus.class);
    for (BookingStatus status : BookingStatus.values()) {
      counts.put(status, 0L);
    }
    bookingRepository
        .countByStatus(ticketPageId)
        .forEach(count -> counts.put(count.getStatus(), count.getCount()));
    return counts;
  }

  // 초대 밴드 이름은 페이지를 만들 때 찍어 둔 출연 팀에서 찾는다
  private Map<Long, String> bandNames(TicketPage page) {
    return concertSnapshotMapper.read(page.getConcertSnapshot()).teams().stream()
        .collect(
            Collectors.toMap(
                ConcertSnapshot.Team::bandId, ConcertSnapshot.Team::bandName, (a, b) -> a));
  }

  // 선택 안함(bandId null)도 키로 넣으려고 HashMap에 직접 담는다
  private Map<Long, BookingRepository.BandSum> byBand(List<BookingRepository.BandSum> sums) {
    Map<Long, BookingRepository.BandSum> byBand = new HashMap<>();
    sums.forEach(sum -> byBand.put(sum.getBandId(), sum));
    return byBand;
  }

  // 다른 공연의 신청 id를 넣어도 찾지 못하게 페이지까지 맞춰 본다
  private Booking pageBooking(TicketPage page, Long bookingId) {
    return bookingRepository
        .findById(bookingId)
        .filter(booking -> booking.getTicketPageId().equals(page.getId()))
        .orElseThrow(() -> new BusinessException(BookingErrorCode.BOOKING_NOT_FOUND));
  }

  // 중복 id는 한 번만. 없는 id나 다른 공연의 신청이 섞이면 404
  private List<Booking> pageBookings(TicketPage page, List<Long> bookingIds) {
    List<Long> ids = bookingIds.stream().distinct().toList();
    List<Booking> bookings = bookingRepository.findAllById(ids);
    boolean allInPage =
        bookings.size() == ids.size()
            && bookings.stream()
                .allMatch(booking -> booking.getTicketPageId().equals(page.getId()));
    if (!allInPage) {
      throw new BusinessException(BookingErrorCode.BOOKING_NOT_FOUND);
    }
    return bookings;
  }

  // 1매당 QR 1개 (#45). 입금 확인되면 관객 QR이 켜진다
  private void issueTickets(Booking booking) {
    for (int i = 0; i < booking.getQuantity(); i++) {
      ticketRepository.save(Ticket.issue(booking.getId()));
    }
  }

  private Concert concert(Long concertId) {
    return concertRepository
        .findWithoutLockByIdAndDeletedAtIsNull(concertId)
        .orElseThrow(() -> new BusinessException(ConcertErrorCode.CONCERT_NOT_FOUND));
  }

  private TicketPage activePage(Long concertId) {
    return ticketPageRepository
        .findByConcertIdAndDeactivatedAtIsNull(concertId)
        .orElseThrow(() -> new BusinessException(TicketErrorCode.TICKET_PAGE_NOT_FOUND));
  }
}
