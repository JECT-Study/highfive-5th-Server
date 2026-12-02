package com.ject.highfive.chat.service;

import com.ject.highfive.chat.entity.ChatRoom;
import com.ject.highfive.concert.entity.ConcertTeam;
import com.ject.highfive.concert.entity.ConcertTeamStatus;
import com.ject.highfive.concert.repository.ConcertTeamRepository;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

// 채팅방의 참여 밴드. 저장하지 않고 요청마다 구한다.
// - 문의방: 공고(또는 프로필) 밴드와 문의 밴드
// - 공연 채팅방: 지금 JOINED인 참여 팀 밴드(주최 포함). 공연에서 빠지면(LEFT·KICKED) 다음 요청부터 빠진다
@Component
@RequiredArgsConstructor
public class ChatRoomParticipants {

  private final ConcertTeamRepository concertTeamRepository;

  public List<Long> bandIdsOf(ChatRoom room) {
    if (room.isConcertRoom()) {
      return concertTeamRepository
          .findLineup(room.getConcertId(), ConcertTeamStatus.JOINED)
          .stream()
          .map(ConcertTeam::getBandId)
          .toList();
    }
    return room.getBandIds();
  }
}
