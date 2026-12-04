package com.ject.highfive.booking.service;

import com.ject.highfive.booking.dto.BookingCreateRequest;
import com.ject.highfive.booking.dto.BookingCreateResponse;
import com.ject.highfive.booking.entity.Booking;
import com.ject.highfive.booking.entity.BookingStatus;
import com.ject.highfive.booking.entity.Ticket;
import com.ject.highfive.booking.exception.BookingErrorCode;
import com.ject.highfive.booking.repository.BookingRepository;
import com.ject.highfive.booking.repository.TicketRepository;
import com.ject.highfive.global.exception.BusinessException;
import com.ject.highfive.ticket.dto.ConcertSnapshot;
import com.ject.highfive.ticket.entity.TicketPage;
import com.ject.highfive.ticket.entity.TicketPageStatus;
import com.ject.highfive.ticket.exception.TicketErrorCode;
import com.ject.highfive.ticket.repository.TicketPageRepository;
import com.ject.highfive.ticket.service.ConcertSnapshotMapper;
import java.time.Clock;
import java.time.LocalDateTime;
import lombok.RequiredArgsConstructor;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

// 신청 검사 순서: 비밀번호 확인(400) → 페이지 존재(404) → 판매 중(409) → 초대 밴드(400)
//   → 같은 번호의 진행 중인 신청(409) → 남은 수량(409)
@Service
@Transactional
@RequiredArgsConstructor
public class BookingService {

  private final TicketPageRepository ticketPageRepository;
  private final BookingRepository bookingRepository;
  private final TicketRepository ticketRepository;
  private final ConcertSnapshotMapper concertSnapshotMapper;
  private final PasswordEncoder passwordEncoder;
  private final Clock clock;

  public BookingCreateResponse apply(String slug, BookingCreateRequest request) {
    if (!request.passwordConfirmed()) {
      throw new BusinessException(BookingErrorCode.PASSWORD_MISMATCH);
    }
    // BCrypt는 일부러 느린 계산이라 락을 잡기 전에 만들어, 같은 페이지의 다른 신청이 기다리지 않게 한다
    final String passwordHash = passwordEncoder.encode(request.password());

    // 페이지 행 락: 같은 페이지 신청을 차례로 처리해 남은 수량·같은 번호 확인이 어긋나지 않는다
    TicketPage page =
        ticketPageRepository
            .findForUpdateBySlugAndDeactivatedAtIsNull(slug)
            .orElseThrow(() -> new BusinessException(TicketErrorCode.TICKET_PAGE_NOT_FOUND));
    ConcertSnapshot concert = concertSnapshotMapper.read(page.getConcertSnapshot());
    LocalDateTime now = LocalDateTime.now(clock);
    // 일시중지·마감·공연 시작 후에는 받지 않는다 (#34)
    if (page.currentStatus(concert.performStartAt(), now) != TicketPageStatus.SELLING) {
      throw new BusinessException(BookingErrorCode.NOT_ACCEPTING);
    }
    final String invitedBandName = invitedBandName(concert, request.invitedBandId());

    // 취소한 신청은 빼고 본다. 취소한 번호는 다시 신청할 수 있다
    if (bookingRepository.existsByTicketPageIdAndPhoneAndStatusNot(
        page.getId(), request.normalizedPhone(), BookingStatus.CANCELED)) {
      throw new BusinessException(BookingErrorCode.ALREADY_BOOKED);
    }
    long soldCount = bookingRepository.sumQuantityExcept(page.getId(), BookingStatus.CANCELED);
    if (soldCount + request.quantity() > page.getSalesLimit()) {
      throw new BusinessException(BookingErrorCode.QUANTITY_EXCEEDED);
    }

    Booking booking = bookingRepository.save(request.toEntity(page, passwordHash, now));
    // 무료 공연·현장 결제는 바로 QR을 준다. 온라인 유료는 입금 확인(#41) 때 발급한다
    if (booking.hasTickets()) {
      issueTickets(booking);
    }
    return BookingCreateResponse.of(booking, page, concert.title(), invitedBandName);
  }

  // 1매당 QR 1개 (#45)
  private void issueTickets(Booking booking) {
    for (int i = 0; i < booking.getQuantity(); i++) {
      ticketRepository.save(Ticket.issue(booking.getId()));
    }
  }

  // 초대 밴드는 공연 페이지의 출연 팀 중에서만 고른다. null이면 선택 안함
  private String invitedBandName(ConcertSnapshot concert, Long invitedBandId) {
    if (invitedBandId == null) {
      return null;
    }
    return concert.teams().stream()
        .filter(team -> team.bandId().equals(invitedBandId))
        .map(ConcertSnapshot.Team::bandName)
        .findFirst()
        .orElseThrow(() -> new BusinessException(BookingErrorCode.INVALID_INVITED_BAND));
  }
}
