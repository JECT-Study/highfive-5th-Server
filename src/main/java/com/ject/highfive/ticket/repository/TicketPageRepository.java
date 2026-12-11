package com.ject.highfive.ticket.repository;

import com.ject.highfive.ticket.entity.TicketPage;
import jakarta.persistence.LockModeType;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface TicketPageRepository extends JpaRepository<TicketPage, Long> {

  // 관리 화면: 공연의 현재 페이지
  Optional<TicketPage> findByConcertIdAndDeactivatedAtIsNull(Long concertId);

  // 관객 링크: 다시 만들기 전의 링크로 들어오면 찾지 못한다 (#34)
  Optional<TicketPage> findBySlugAndDeactivatedAtIsNull(String slug);

  // 관객 신청(#35)용. 같은 페이지의 신청을 차례로 처리해 남은 수량·같은 번호 확인이 어긋나지 않게 한다
  @Lock(LockModeType.PESSIMISTIC_WRITE)
  Optional<TicketPage> findForUpdateBySlugAndDeactivatedAtIsNull(String slug);

  // 입금 확인·확인 취소(#41, #42)를 관객 신청·취소와 차례로 처리한다
  @Lock(LockModeType.PESSIMISTIC_WRITE)
  Optional<TicketPage> findForUpdateByConcertIdAndDeactivatedAtIsNull(Long concertId);

  // 종료 후 삭제(JECT-234): 끝난 공연의 페이지 중 스냅샷에 SEARCHED 곡이 남은 것만. 한 번 지우면 더는 걸리지 않는다
  @Query(
      "select p from TicketPage p where p.concertSnapshot like '%\"type\":\"SEARCHED\"%'"
          + " and p.concertId in (select c.id from Concert c where c.performDate < :today)")
  List<TicketPage> findEndedConcertPagesWithSearchedSongs(@Param("today") LocalDate today);

  // 개인정보 파기 대상 (#56): 공연 날짜가 기준일 전이고 아직 파기하지 않은 페이지.
  // 삭제된 공연과 다시 만들기 전의 페이지도 포함한다
  @Query(
      "select p.id as ticketPageId, c.id as concertId, c.performDate as performDate"
          + " from TicketPage p, Concert c"
          + " where p.concertId = c.id and c.performDate < :cutoff"
          + " and p.personalInfoPurgedAt is null")
  List<PurgeTarget> findPurgeTargets(@Param("cutoff") LocalDate cutoff);

  interface PurgeTarget {
    Long getTicketPageId();

    Long getConcertId();

    LocalDate getPerformDate();
  }
}
