package com.ject.highfive.chat.service;

import com.ject.highfive.chat.entity.ChatRoom;
import com.ject.highfive.chat.repository.ChatRoomRepository;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

// 대표자 변경 안내 (기획서 #20): 밴드가 참여한 채팅방마다 "대표자가 OO님으로 변경되었습니다"를 남긴다.
// 입력 권한은 요청마다 밴드의 현재 LEADER로 계산하므로 여기서 따로 바꿀 것이 없다
@Service
@RequiredArgsConstructor
public class ChatLeaderChangeService {

  private final ChatRoomRepository chatRoomRepository;
  private final ChatMessageService chatMessageService;

  // 위임이 커밋된 뒤(AFTER_COMMIT)에 불려 쓸 트랜잭션이 없으므로 새로 연다
  @Transactional(propagation = Propagation.REQUIRES_NEW)
  public int announce(Long bandId, Long newLeaderUserId) {
    List<ChatRoom> rooms = chatRoomRepository.findRoomsOfBand(bandId);
    rooms.forEach(room -> chatMessageService.saveLeaderChanged(room, bandId, newLeaderUserId));
    return rooms.size();
  }
}
