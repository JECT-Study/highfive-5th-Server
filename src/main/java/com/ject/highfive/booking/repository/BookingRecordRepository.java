package com.ject.highfive.booking.repository;

import com.ject.highfive.booking.entity.BookingRecord;
import java.time.LocalDate;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface BookingRecordRepository extends JpaRepository<BookingRecord, Long> {

  // 보관 기한이 지난 기록 삭제 (약관 제37조). 분쟁 기록은 3년, 계약·결제 기록은 5년이면 지워진다
  @Modifying
  @Query("delete from BookingRecord r where r.retainUntil < :today")
  int deleteExpired(@Param("today") LocalDate today);
}
