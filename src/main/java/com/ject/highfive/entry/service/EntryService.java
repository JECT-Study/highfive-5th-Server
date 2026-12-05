package com.ject.highfive.entry.service;

import com.ject.highfive.booking.entity.Booking;
import com.ject.highfive.booking.entity.Ticket;
import com.ject.highfive.booking.repository.BookingRepository;
import com.ject.highfive.booking.repository.TicketRepository;
import com.ject.highfive.concert.exception.ConcertErrorCode;
import com.ject.highfive.concert.repository.ConcertRepository;
import com.ject.highfive.concert.service.TempPermissionChecker;
import com.ject.highfive.entry.dto.EntryResponse;
import com.ject.highfive.entry.dto.EntryScanRequest;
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
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

// 현장 입장 (#45). 참여 팀 멤버 모두 할 수 있다
@Service
@Transactional
@RequiredArgsConstructor
public class EntryService {

  private final ConcertRepository concertRepository;
  private final TicketPageRepository ticketPageRepository;
  private final BookingRepository bookingRepository;
  private final TicketRepository ticketRepository;
  private final TempPermissionChecker tempPermissionChecker;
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

    LocalDateTime now = LocalDateTime.now(clock);
    ticket.enter(userId, now);
    booking.enter(userId, now);
    return response(page, booking, now);
  }

  // 같은 QR을 동시에 스캔해도 1번만 처리되고, 관객 취소·확인 취소와도 겹치지 않게 페이지 행 락
  private TicketPage lockedPage(Long concertId, Long userId) {
    concertRepository
        .findWithoutLockByIdAndDeletedAtIsNull(concertId)
        .orElseThrow(() -> new BusinessException(ConcertErrorCode.CONCERT_NOT_FOUND));
    tempPermissionChecker.findParticipantBandIds(concertId, userId);
    return ticketPageRepository
        .findForUpdateByConcertIdAndDeactivatedAtIsNull(concertId)
        .orElseThrow(() -> new BusinessException(TicketErrorCode.TICKET_PAGE_NOT_FOUND));
  }

  private EntryResponse response(TicketPage page, Booking booking, LocalDateTime enteredAt) {
    List<Ticket> tickets = ticketRepository.findByBookingIdOrderByIdAsc(booking.getId());
    int remainingCount = (int) tickets.stream().filter(ticket -> !ticket.isEntered()).count();
    return EntryResponse.of(
        booking, remainingCount, invitedBandName(page, booking.getInvitedBandId()), enteredAt);
  }

  // 초대 밴드 이름은 페이지를 만들 때 찍어 둔 출연 팀에서 찾는다. null이면 선택 안함
  private String invitedBandName(TicketPage page, Long invitedBandId) {
    if (invitedBandId == null) {
      return null;
    }
    return concertSnapshotMapper.read(page.getConcertSnapshot()).teams().stream()
        .filter(team -> team.bandId().equals(invitedBandId))
        .map(ConcertSnapshot.Team::bandName)
        .findFirst()
        .orElse(null);
  }
}
