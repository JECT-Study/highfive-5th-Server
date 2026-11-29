package com.ject.highfive.chat.service;

import com.ject.highfive.chat.entity.ChatRoom;
import com.ject.highfive.chat.entity.InquiryStatus;
import com.ject.highfive.chat.exception.ChatErrorCode;
import com.ject.highfive.global.exception.AuthErrorCode;
import com.ject.highfive.global.exception.BusinessException;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

// 권한을 저장하지 않고 요청마다 밴드 소속으로 계산한다.
// 대표자가 바뀌거나 밴드를 나가면 따로 처리하지 않아도 바로 반영된다
@Component
@RequiredArgsConstructor
public class ChatAccessChecker {

  private final ChatBandReader chatBandReader;

  // 방의 두 밴드 중 하나의 멤버면 볼 수 있다
  public void checkReadable(ChatRoom room, Long userId) {
    if (findMyBandIds(room, userId).isEmpty()) {
      throw new BusinessException(AuthErrorCode.FORBIDDEN);
    }
  }

  // 방의 두 밴드 중 내가 속한 밴드. 방 상세의 myBandIds
  public List<Long> findMyBandIds(ChatRoom room, Long userId) {
    return chatBandReader.findBandIds(userId).stream().filter(room::hasBand).sorted().toList();
  }

  // 메시지를 보낼 밴드를 정한다. 방의 두 밴드 중 내가 대표자인 밴드만 보낼 수 있다.
  // 양쪽 밴드의 대표자면 requestedBandId로 고른다
  public Long resolveWritableBand(ChatRoom room, Long userId, Long requestedBandId) {
    List<Long> writable = findWritableBandIds(room, userId);
    if (writable.isEmpty()) {
      throw new BusinessException(AuthErrorCode.FORBIDDEN);
    }
    if (requestedBandId != null) {
      if (!writable.contains(requestedBandId)) {
        throw new BusinessException(AuthErrorCode.FORBIDDEN);
      }
      return requestedBandId;
    }
    if (writable.size() > 1) {
      throw new BusinessException(ChatErrorCode.SENDER_BAND_REQUIRED);
    }
    return writable.get(0);
  }

  // 입력창을 열지 (아니면 "대표자만 메시지를 보낼 수 있어요" 안내)
  public boolean canWrite(ChatRoom room, Long userId) {
    return !findWritableBandIds(room, userId).isEmpty();
  }

  // 수락·거절 버튼을 보여 줄지
  public boolean canAnswer(ChatRoom room, Long userId) {
    return room.getInquiryStatus() == InquiryStatus.PENDING
        && chatBandReader.isLeader(userId, room.getTargetBandId());
  }

  // 수락·거절은 공고를 올린 밴드의 현재 대표자만 할 수 있다
  public void checkTargetLeader(ChatRoom room, Long userId) {
    if (!chatBandReader.isLeader(userId, room.getTargetBandId())) {
      throw new BusinessException(AuthErrorCode.FORBIDDEN);
    }
  }

  private List<Long> findWritableBandIds(ChatRoom room, Long userId) {
    return room.getBandIds().stream()
        .filter(bandId -> chatBandReader.isLeader(userId, bandId))
        .toList();
  }
}
