package com.ject.highfive.booking.repository;

import com.ject.highfive.booking.entity.Booking;
import com.ject.highfive.booking.entity.BookingStatus;
import java.util.Collection;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface BookingRepository extends JpaRepository<Booking, Long> {

  // 같은 번호로 진행 중인 신청이 있는지 (취소한 신청은 빼서 다시 신청할 수 있다)
  boolean existsByTicketPageIdAndPhoneAndStatusNot(
      Long ticketPageId, String phone, BookingStatus status);

  // 판매된 수량: 취소되지 않은 신청의 수량 합 (#35 남은 수량, #34 판매 카드)
  @Query(
      "select coalesce(sum(b.quantity), 0) from Booking b"
          + " where b.ticketPageId = :ticketPageId and b.status <> :canceled")
  long sumQuantityExcept(
      @Param("ticketPageId") Long ticketPageId, @Param("canceled") BookingStatus canceled);

  // 상태별 수량 합 (#34 판매 카드의 입금 확인 수)
  @Query(
      "select coalesce(sum(b.quantity), 0) from Booking b"
          + " where b.ticketPageId = :ticketPageId and b.status in :statuses")
  long sumQuantityByStatusIn(
      @Param("ticketPageId") Long ticketPageId,
      @Param("statuses") Collection<BookingStatus> statuses);
}
