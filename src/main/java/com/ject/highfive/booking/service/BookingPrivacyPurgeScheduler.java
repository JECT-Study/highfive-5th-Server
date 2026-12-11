package com.ject.highfive.booking.service;

import com.ject.highfive.ticket.repository.TicketPageRepository.PurgeTarget;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

// 하루 한 번 관객 개인정보 파기와 기한 지난 거래 기록 삭제 (#56).
// 공연마다 따로 처리해 한 공연이 실패해도 나머지는 진행한다. 서버가 한 대라 분산 락은 두지 않는다
@Slf4j
@Component
@RequiredArgsConstructor
public class BookingPrivacyPurgeScheduler {

  private final BookingPrivacyPurgeService purgeService;

  @Scheduled(cron = "0 30 3 * * *", zone = "Asia/Seoul")
  public void run() {
    int pages = 0;
    int bookings = 0;
    for (PurgeTarget target : purgeService.findTargets()) {
      try {
        bookings += purgeService.purge(target);
        pages++;
      } catch (RuntimeException e) {
        log.error("개인정보 파기에 실패했습니다. ticketPageId={}", target.getTicketPageId(), e);
      }
    }
    int expired = purgeService.deleteExpiredRecords();
    log.info("개인정보 파기: 페이지 {}개, 신청 {}건. 기한 지난 거래 기록 {}건 삭제", pages, bookings, expired);
  }
}
