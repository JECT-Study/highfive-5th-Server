package com.ject.highfive.chat.service;

import com.ject.highfive.chat.dto.ChatRoomDetailResponse.BlockTargetResponse;
import com.ject.highfive.chat.entity.ChatRoom;
import com.ject.highfive.chat.exception.ChatErrorCode;
import com.ject.highfive.chat.repository.ChatRoomRepository;
import com.ject.highfive.global.exception.BusinessException;
import com.ject.highfive.global.exception.ConstraintViolations;
import com.ject.highfive.moderation.entity.UserBlock;
import com.ject.highfive.moderation.repository.UserBlockRepository;
import com.ject.highfive.user.entity.User;
import com.ject.highfive.user.repository.UserRepository;
import java.util.List;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;

// 문의 채팅방 차단 (JECT-82, 기획서 #60). 상대 밴드의 지금 대표자(사람)를 차단하고, 그 방을 내 메시지함에서 숨긴다.
// 상대에게는 알리지 않고 상대 쪽 방은 그대로다. 차단한 사이의 새 문의는 ChatRoomService가 막는다.
// 트랜잭션을 걸지 않는다: 차단 기록과 방 숨김을 각자 저장하고, 같은 차단이 동시에 와서 UNIQUE에 걸려도
// 이미 차단된 것이므로 이어서 방을 숨긴다 (ChatRoomUserStateService와 같은 방식)
@Service
@RequiredArgsConstructor
public class ChatBlockService {

  private final ChatRoomRepository chatRoomRepository;
  private final ChatAccessChecker chatAccessChecker;
  private final ChatBandReader chatBandReader;
  private final ChatRoomUserStateService chatRoomUserStateService;
  private final UserBlockRepository userBlockRepository;
  private final UserRepository userRepository;

  public void block(Long roomId, Long userId) {
    ChatRoom room =
        chatRoomRepository
            .findById(roomId)
            .orElseThrow(() -> new BusinessException(ChatErrorCode.ROOM_NOT_FOUND));
    chatAccessChecker.checkReadable(room, userId);
    if (room.isConcertRoom()) {
      throw new BusinessException(ChatErrorCode.NOT_BLOCKABLE_ROOM);
    }
    Long targetUserId =
        counterpartBandId(room, userId)
            .flatMap(this::leaderOf)
            .orElseThrow(() -> new BusinessException(ChatErrorCode.BLOCK_TARGET_NOT_FOUND));
    saveBlock(userId, targetUserId);
    chatRoomUserStateService.markBlocked(room.getId(), userId);
  }

  // 방 상세의 차단하기 대상. 차단할 수 없는 방(공연 채팅방, 상대 대표자 없음, 두 밴드 모두 소속)이면 null
  public BlockTargetResponse findBlockTarget(ChatRoom room, Long userId) {
    if (room.isConcertRoom()) {
      return null;
    }
    Optional<Long> bandId = counterpartBandId(room, userId);
    Optional<Long> leaderId = bandId.flatMap(this::leaderOf);
    if (leaderId.isEmpty()) {
      return null;
    }
    ChatBandSummary band = chatBandReader.findSummaries(List.of(bandId.get())).get(bandId.get());
    String nickname = userRepository.findById(leaderId.get()).map(User::getNickname).orElse(null);
    return new BlockTargetResponse(
        bandId.get(), band == null ? null : band.name(), leaderId.get(), nickname);
  }

  // 문의방에서 내 쪽이 아닌 밴드. 두 밴드 모두에 속했으면 정할 수 없다
  private Optional<Long> counterpartBandId(ChatRoom room, Long userId) {
    List<Long> myBandIds = chatAccessChecker.findMyBandIds(room, userId);
    List<Long> others = room.getBandIds().stream().filter(id -> !myBandIds.contains(id)).toList();
    return others.size() == 1 ? Optional.of(others.get(0)) : Optional.empty();
  }

  // 밴드의 지금 대표자. 탈퇴했거나 밴드가 삭제됐으면 없다 (탈퇴한 사용자는 차단할 수 없다)
  private Optional<Long> leaderOf(Long bandId) {
    return chatBandReader.findLeaderUserIds(List.of(bandId)).stream().findFirst();
  }

  private void saveBlock(Long blockerUserId, Long blockedUserId) {
    if (userBlockRepository.existsByBlockerUserIdAndBlockedUserId(blockerUserId, blockedUserId)) {
      return;
    }
    try {
      userBlockRepository.save(UserBlock.of(blockerUserId, blockedUserId));
    } catch (DataIntegrityViolationException e) {
      if (!ConstraintViolations.isViolationOf(e, UserBlock.BLOCKER_BLOCKED_UNIQUE_CONSTRAINT)) {
        throw e;
      }
    }
  }
}
