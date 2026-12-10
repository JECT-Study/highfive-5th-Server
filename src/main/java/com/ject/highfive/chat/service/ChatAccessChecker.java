package com.ject.highfive.chat.service;

import com.ject.highfive.chat.entity.ChatRoom;
import com.ject.highfive.chat.entity.InquiryStatus;
import com.ject.highfive.chat.exception.ChatErrorCode;
import com.ject.highfive.chat.repository.ChatRoomUserStateRepository;
import com.ject.highfive.global.exception.AuthErrorCode;
import com.ject.highfive.global.exception.BusinessException;
import java.util.List;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

// 권한을 저장하지 않고 요청마다 밴드 소속으로 계산한다.
// 대표자가 바뀌거나 밴드를 나가거나 공연에서 빠지면 따로 처리하지 않아도 바로 반영된다
@Component
@RequiredArgsConstructor
public class ChatAccessChecker {

  private final ChatBandReader chatBandReader;
  private final ChatRoomParticipants chatRoomParticipants;
  private final ChatRoomUserStateRepository chatRoomUserStateRepository;

  // 볼 수 있는 참여 밴드가 있어야 한다 (findMyBandIds)
  public void checkReadable(ChatRoom room, Long userId) {
    if (findMyBandIds(room, userId).isEmpty()) {
      throw new BusinessException(AuthErrorCode.FORBIDDEN);
    }
  }

  // 방의 참여 밴드 중 내가 볼 수 있는 밴드. 방 상세의 myBandIds
  // - 공연 채팅방: 내가 속한 참여 팀. 대표자는 입력하고 팀원은 보기만 한다 (#30).
  //   사람마다 나가며, 내가 나간 방은 다시 볼 수 없다 (#22)
  // - 문의방: 내가 대표자인 밴드만. 문의는 양쪽 대표자끼리의 1대1 대화라 팀원은 볼 수 없다 (#19).
  //   대표자를 위임하면 방도 새 대표자에게 넘어간다 (#20). 그 밴드 쪽이 나간 방은 볼 수 없다 (#22)
  public List<Long> findMyBandIds(ChatRoom room, Long userId) {
    if (room.isConcertRoom()
        && chatRoomUserStateRepository.existsByRoomIdAndUserIdAndLeftAtIsNotNull(
            room.getId(), userId)) {
      return List.of();
    }
    Set<Long> myBandIds = chatBandReader.findBandIds(userId);
    if (myBandIds.isEmpty()) {
      return List.of();
    }
    return chatRoomParticipants.bandIdsOf(room).stream()
        .filter(myBandIds::contains)
        .filter(bandId -> !room.hasLeft(bandId))
        .filter(bandId -> room.isConcertRoom() || chatBandReader.isLeader(userId, bandId))
        .sorted()
        .toList();
  }

  // 메시지를 보낸 팀. 방의 참여 밴드 중 내가 대표자인 밴드 전부 (#30: 두 팀 모두의 대표자면 두 팀을 같이 표시).
  // 대표자인 밴드가 없으면 보낼 수 없다(403). 상대가 나간 문의방이면 CHAT_014. id 순서로 돌려준다
  public List<Long> resolveSenderBands(ChatRoom room, Long userId) {
    List<Long> writable = findWritableBandIds(room, userId);
    if (writable.isEmpty()) {
      throw new BusinessException(AuthErrorCode.FORBIDDEN);
    }
    if (room.isClosed()) {
      throw new BusinessException(ChatErrorCode.COUNTERPART_LEFT);
    }
    return writable;
  }

  // 입력창을 열지. 상대가 나간 문의방이면 false (counterpartLeft로 안내)
  public boolean canWrite(ChatRoom room, Long userId) {
    return !room.isClosed() && !findWritableBandIds(room, userId).isEmpty();
  }

  // 수락·거절 버튼을 보여 줄지
  public boolean canAnswer(ChatRoom room, Long userId) {
    return room.isAnswerable()
        && !room.isClosed()
        && room.getInquiryStatus() == InquiryStatus.PENDING
        && chatBandReader.isLeader(userId, room.getTargetBandId());
  }

  // 수락·거절은 공고를 올린 밴드의 현재 대표자만 할 수 있다. 수락·거절이 없는 방이면 CHAT_008.
  // 우리 쪽이 나간 방이면 403(방을 볼 수 없다), 상대가 나간 방이면 CHAT_014
  public void checkTargetLeader(ChatRoom room, Long userId) {
    if (!room.isAnswerable()) {
      throw new BusinessException(ChatErrorCode.NOT_ANSWERABLE);
    }
    if (!chatBandReader.isLeader(userId, room.getTargetBandId())
        || room.hasLeft(room.getTargetBandId())) {
      throw new BusinessException(AuthErrorCode.FORBIDDEN);
    }
    if (room.isClosed()) {
      throw new BusinessException(ChatErrorCode.COUNTERPART_LEFT);
    }
  }

  // 내가 속한 참여 밴드 중 대표자인 밴드. 공연 채팅방은 참여 밴드가 많을 수 있어 내 밴드부터 좁힌다
  private List<Long> findWritableBandIds(ChatRoom room, Long userId) {
    return findMyBandIds(room, userId).stream()
        .filter(bandId -> chatBandReader.isLeader(userId, bandId))
        .toList();
  }
}
