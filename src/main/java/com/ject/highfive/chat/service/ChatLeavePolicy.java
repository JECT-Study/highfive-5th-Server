package com.ject.highfive.chat.service;

import com.ject.highfive.chat.entity.ChatRoom;
import com.ject.highfive.chat.exception.ChatErrorCode;
import com.ject.highfive.concert.entity.Concert;
import com.ject.highfive.concert.repository.ConcertRepository;
import com.ject.highfive.global.exception.BusinessException;
import java.time.Clock;
import java.time.LocalDate;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

// 채팅방을 나갈 수 있는지 (기획서 22번). 나가기 API·방 상세·메시지함이 같은 규칙을 쓴다
// - 문의방: 언제든
// - 공연 채팅방: 공연일이 끝난(그날 23:59가 지난) 뒤에만. 공연일이 미정이면 나갈 수 없다
@Component
@RequiredArgsConstructor
public class ChatLeavePolicy {

  private final ConcertRepository concertRepository;
  private final Clock clock;

  public boolean canLeave(ChatRoom room) {
    if (!room.isConcertRoom()) {
      return true;
    }
    return canLeaveConcertRoom(concertRepository.findById(room.getConcertId()).orElse(null));
  }

  // 메시지함처럼 공연을 이미 읽어 둔 경우 다시 조회하지 않고 판단한다
  public boolean canLeaveConcertRoom(Concert concert) {
    return concert != null
        && concert.getPerformDate() != null
        && LocalDate.now(clock).isAfter(concert.getPerformDate());
  }

  public void checkLeavable(ChatRoom room) {
    if (!canLeave(room)) {
      throw new BusinessException(ChatErrorCode.CONCERT_ROOM_NOT_LEAVABLE);
    }
  }
}
