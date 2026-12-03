package com.ject.highfive.support;

import com.ject.highfive.ticket.entity.TicketPage;
import java.time.LocalDateTime;
import java.util.UUID;

// 유료 공연 기본 페이지: 1장 15,000원, 100장, 취소 마감 2999-12-20 18:00
public final class TicketPageFixture {

  private TicketPageFixture() {}

  public static TicketPage ticketPage(Long concertId) {
    return TicketPage.builder()
        .concertId(concertId)
        .slug(UUID.randomUUID().toString().replace("-", ""))
        .price(15000)
        .salesLimit(100)
        .cancelDeadline(LocalDateTime.of(2999, 12, 20, 18, 0))
        .bankName("국민은행")
        .accountNumber("12345678901234")
        .accountHolder("홍길동")
        .contactPhone("010-1234-5678")
        .concertSnapshot("{}")
        .createdBy(1L)
        .build();
  }
}
