package com.ject.highfive.booking.service;

import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verify;

import com.ject.highfive.ticket.repository.TicketPageRepository;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class BookingPrivacyPurgeSchedulerTest {

  @Mock BookingPrivacyPurgeService purgeService;
  @InjectMocks BookingPrivacyPurgeScheduler scheduler;

  private record Target(Long getTicketPageId, Long getConcertId, LocalDate getPerformDate)
      implements TicketPageRepository.PurgeTarget {}

  @Test
  @DisplayName("한 공연의 파기가 실패해도 다음 공연과 기한 지난 기록 삭제는 계속한다")
  void continuesAfterFailure() {
    Target first = new Target(1L, 7L, LocalDate.of(2025, 6, 1));
    Target second = new Target(2L, 8L, LocalDate.of(2025, 6, 2));
    given(purgeService.findTargets()).willReturn(List.of(first, second));
    given(purgeService.purge(first)).willThrow(new RuntimeException("DB 오류"));

    scheduler.run();

    verify(purgeService).purge(second);
    verify(purgeService).deleteExpiredRecords();
  }
}
