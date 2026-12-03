package com.ject.highfive.chat.service;

import com.ject.highfive.band.service.BandLeaderDelegatedEvent;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

// 밴드의 대표자 위임 이벤트를 받아 채팅방에 안내를 남긴다.
// 위임이 롤백되면 안내도 없도록 커밋된 뒤에만 받는다 (BandLeaderDelegatedEvent 주석의 요청)
@Slf4j
@Component
@RequiredArgsConstructor
public class ChatLeaderChangedListener {

  private final ChatLeaderChangeService chatLeaderChangeService;

  @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
  public void onLeaderDelegated(BandLeaderDelegatedEvent event) {
    try {
      chatLeaderChangeService.announce(event.bandId(), event.newLeaderUserId());
    } catch (RuntimeException e) {
      // 위임은 이미 끝났다. 안내가 빠지는 것보다 위임 API가 실패로 보이는 게 더 나쁘므로 기록만 남긴다
      log.error(
          "대표자 변경 안내를 남기지 못했습니다. bandId={}, newLeaderUserId={}",
          event.bandId(),
          event.newLeaderUserId(),
          e);
    }
  }
}
