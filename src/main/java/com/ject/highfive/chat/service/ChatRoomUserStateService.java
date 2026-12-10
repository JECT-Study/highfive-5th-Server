package com.ject.highfive.chat.service;

import com.ject.highfive.chat.entity.ChatRoom;
import com.ject.highfive.chat.entity.ChatRoomUserState;
import com.ject.highfive.chat.exception.ChatErrorCode;
import com.ject.highfive.chat.repository.ChatMessageRepository;
import com.ject.highfive.chat.repository.ChatRoomRepository;
import com.ject.highfive.chat.repository.ChatRoomUserStateRepository;
import com.ject.highfive.global.exception.BusinessException;
import com.ject.highfive.global.exception.ConstraintViolations;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.function.Consumer;
import java.util.function.ToIntFunction;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;

// 채팅방의 사용자별 상태: 읽음 처리, 나가기 (JECT-82). 상태는 사람마다 따로 저장한다.
// 일부러 @Transactional을 걸지 않는다. 같은 사람의 첫 요청이 동시에 오면 새 행 저장이 UNIQUE에 걸리는데,
// 한 트랜잭션 안이면 그 뒤에 무엇을 해도 롤백만 가능한 상태라 500이 난다.
// 저장·갱신이 각자 자기 트랜잭션에서 끝나야 위반 뒤에 기존 행을 갱신할 수 있다
@Service
@RequiredArgsConstructor
public class ChatRoomUserStateService {

  private final ChatRoomRepository chatRoomRepository;
  private final ChatMessageRepository chatMessageRepository;
  private final ChatRoomUserStateRepository stateRepository;
  private final ChatAccessChecker chatAccessChecker;
  private final Clock clock;
  private final ChatLeavePolicy chatLeavePolicy;
  private final ApplicationEventPublisher eventPublisher;

  // 읽음 위치는 앞으로만 움직인다
  public void markRead(Long roomId, Long userId, Long messageId) {
    findReadableRoom(roomId, userId);
    if (!chatMessageRepository.existsByIdAndRoomId(messageId, roomId)) {
      throw new BusinessException(ChatErrorCode.MESSAGE_NOT_IN_ROOM);
    }
    upsert(
        roomId,
        userId,
        repository -> repository.markRead(roomId, userId, messageId),
        state -> state.markRead(messageId));
  }

  // 나가기 (#22)
  // - 문의방: 방에서 내 밴드 쪽이 나간다. 메시지함에 다시 나타나지 않고 방도 열 수 없다.
  //   대표자를 위임해도 그 밴드에는 다시 나타나지 않는다
  // - 공연 채팅방: 사람마다 메시지함에서 숨긴다. 공연이 끝난 뒤에만 나갈 수 있다 (CHAT_009)
  public void leave(Long roomId, Long userId) {
    ChatRoom room = findReadableRoom(roomId, userId);
    chatLeavePolicy.checkLeavable(room);
    LocalDateTime now = LocalDateTime.now(clock);
    if (room.isConcertRoom()) {
      upsert(
          roomId,
          userId,
          repository -> repository.markLeft(roomId, userId, now),
          state -> state.leave(now));
      return;
    }
    // 내가 대표자이고 아직 나가지 않은 쪽. 두 쪽 모두의 대표자면 두 쪽 다 나간다
    for (Long bandId : chatAccessChecker.findMyBandIds(room, userId)) {
      if (room.isTargetBand(bandId)) {
        chatRoomRepository.markTargetLeft(roomId, now);
      } else {
        chatRoomRepository.markInquirerLeft(roomId, now);
      }
    }
    // 저장은 위에서 각자 커밋됐다. 열어 둔 화면의 구독을 끊도록 알린다
    eventPublisher.publishEvent(new ChatRoomLeftEvent(roomId));
  }

  private ChatRoom findReadableRoom(Long roomId, Long userId) {
    ChatRoom room =
        chatRoomRepository
            .findById(roomId)
            .orElseThrow(() -> new BusinessException(ChatErrorCode.ROOM_NOT_FOUND));
    chatAccessChecker.checkReadable(room, userId);
    return room;
  }

  // 행이 있으면 벌크 UPDATE로 바꾸고, 없으면 새로 만든다.
  // update가 0이면 행이 없거나 이미 원하는 상태다(읽음 위치가 이미 더 뒤인 경우)
  private void upsert(
      Long roomId,
      Long userId,
      ToIntFunction<ChatRoomUserStateRepository> update,
      Consumer<ChatRoomUserState> applyToNew) {
    if (update.applyAsInt(stateRepository) > 0) {
      return;
    }
    if (stateRepository.findByRoomIdAndUserId(roomId, userId).isPresent()) {
      return;
    }
    ChatRoomUserState state = ChatRoomUserState.of(roomId, userId);
    applyToNew.accept(state);
    try {
      stateRepository.saveAndFlush(state);
    } catch (DataIntegrityViolationException e) {
      if (!ConstraintViolations.isViolationOf(e, ChatRoomUserState.ROOM_USER_UNIQUE_CONSTRAINT)) {
        throw e;
      }
      // 다른 요청이 같은 행을 먼저 만들었다. 그 행에 다시 적용한다
      update.applyAsInt(stateRepository);
    }
  }

  // 이 방의 새 메시지 푸시를 끄거나 켠다 (#22). 방을 볼 수 있는 사람이면 팀원도 할 수 있다
  public void changeMuted(Long roomId, Long userId, boolean muted) {
    findReadableRoom(roomId, userId);
    upsert(
        roomId,
        userId,
        repository -> repository.markMuted(roomId, userId, muted),
        state -> state.changeMuted(muted));
  }

  // 차단한 방을 숨긴다 (#60). 권한 확인은 부른 쪽이 했다
  public void markBlocked(Long roomId, Long userId) {
    upsert(
        roomId,
        userId,
        repository -> repository.markBlocked(roomId, userId),
        ChatRoomUserState::block);
  }
}
