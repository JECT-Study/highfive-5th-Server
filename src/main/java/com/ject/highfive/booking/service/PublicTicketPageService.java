package com.ject.highfive.booking.service;

import com.ject.highfive.booking.dto.PublicTicketPageResponse;
import com.ject.highfive.booking.entity.BookingStatus;
import com.ject.highfive.booking.repository.BookingRepository;
import com.ject.highfive.global.exception.BusinessException;
import com.ject.highfive.ticket.entity.TicketPage;
import com.ject.highfive.ticket.exception.TicketErrorCode;
import com.ject.highfive.ticket.repository.TicketPageRepository;
import com.ject.highfive.ticket.service.ConcertSnapshotMapper;
import java.time.Clock;
import java.time.LocalDateTime;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

// 관객이 로그인 없이 링크로 들어와 보는 공연 페이지 (#35).
// 다시 만들기(#34) 전의 링크는 찾지 못해 404가 된다
@Service
@Transactional(readOnly = true)
@RequiredArgsConstructor
public class PublicTicketPageService {

  private final TicketPageRepository ticketPageRepository;
  private final BookingRepository bookingRepository;
  private final ConcertSnapshotMapper concertSnapshotMapper;
  private final Clock clock;

  public PublicTicketPageResponse get(String slug) {
    TicketPage page =
        ticketPageRepository
            .findBySlugAndDeactivatedAtIsNull(slug)
            .orElseThrow(() -> new BusinessException(TicketErrorCode.TICKET_PAGE_NOT_FOUND));
    long soldCount = bookingRepository.sumQuantityExcept(page.getId(), BookingStatus.CANCELED);
    return PublicTicketPageResponse.of(
        page,
        concertSnapshotMapper.read(page.getConcertSnapshot()),
        soldCount,
        LocalDateTime.now(clock));
  }
}
