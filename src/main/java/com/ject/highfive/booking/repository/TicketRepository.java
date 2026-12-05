package com.ject.highfive.booking.repository;

import com.ject.highfive.booking.entity.Ticket;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface TicketRepository extends JpaRepository<Ticket, Long> {

  // 내 티켓(#38)의 QR 목록. 발급 순서대로
  List<Ticket> findByBookingIdOrderByIdAsc(Long bookingId);

  // QR 스캔 입장 (#45)
  Optional<Ticket> findByQrToken(String qrToken);

  // 이름 검색 입장(#46)의 남은 입장 인원. 검색 결과의 QR을 한 번에 읽는다
  List<Ticket> findByBookingIdIn(Collection<Long> bookingIds);

  // 입장 현황 (#47): 이 페이지에서 입장 처리된 QR 수
  @Query(
      "select count(t) from Ticket t, Booking b"
          + " where t.bookingId = b.id and b.ticketPageId = :ticketPageId"
          + " and t.enteredAt is not null")
  long countEnteredByTicketPageId(@Param("ticketPageId") Long ticketPageId);
}
