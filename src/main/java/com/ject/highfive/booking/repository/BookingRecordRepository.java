package com.ject.highfive.booking.repository;

import com.ject.highfive.booking.entity.BookingRecord;
import org.springframework.data.jpa.repository.JpaRepository;

public interface BookingRecordRepository extends JpaRepository<BookingRecord, Long> {}
