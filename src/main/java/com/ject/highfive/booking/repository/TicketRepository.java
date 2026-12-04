package com.ject.highfive.booking.repository;

import com.ject.highfive.booking.entity.Ticket;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface TicketRepository extends JpaRepository<Ticket, Long> {

  // 내 티켓(#38)의 QR 목록. 발급 순서대로
  List<Ticket> findByBookingIdOrderByIdAsc(Long bookingId);
}
