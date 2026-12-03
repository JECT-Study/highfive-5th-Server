package com.ject.highfive.ticket.repository;

import com.ject.highfive.ticket.entity.TicketPage;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface TicketPageRepository extends JpaRepository<TicketPage, Long> {

  // 관리 화면: 공연의 현재 페이지
  Optional<TicketPage> findByConcertIdAndDeactivatedAtIsNull(Long concertId);

  // 관객 링크: 다시 만들기 전의 링크로 들어오면 찾지 못한다 (#34)
  Optional<TicketPage> findBySlugAndDeactivatedAtIsNull(String slug);
}
