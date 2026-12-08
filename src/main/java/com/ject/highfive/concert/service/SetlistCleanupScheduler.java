package com.ject.highfive.concert.service;

import java.time.Clock;
import java.time.LocalDate;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@RequiredArgsConstructor
public class SetlistCleanupScheduler {

  private final SetlistCleanupService setlistCleanupService;
  private final Clock clock;

  // 주기는 임시안이다(D19 "남은 것"). 서버가 한 대라 분산 락은 두지 않는다
  @Scheduled(cron = "0 10 0 * * *", zone = "Asia/Seoul")
  public void run() {
    int deleted = setlistCleanupService.deleteSearchedSongsOfEndedConcerts(LocalDate.now(clock));
    log.info("끝난 공연의 검색 곡 {}건을 지웠습니다.", deleted);
  }
}
