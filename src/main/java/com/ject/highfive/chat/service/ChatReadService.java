package com.ject.highfive.chat.service;

import com.ject.highfive.chat.entity.ChatRoom;
import com.ject.highfive.chat.entity.ChatRoomUserState;
import com.ject.highfive.chat.exception.ChatErrorCode;
import com.ject.highfive.chat.repository.ChatMessageRepository;
import com.ject.highfive.chat.repository.ChatRoomRepository;
import com.ject.highfive.chat.repository.ChatRoomUserStateRepository;
import com.ject.highfive.global.exception.BusinessException;
import com.ject.highfive.global.exception.ConstraintViolations;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;

// 읽음 처리 (JECT-82). 읽음 위치는 사람마다 따로 저장하고 앞으로만 움직인다
@Service
@RequiredArgsConstructor
public class ChatReadService {

  private final ChatRoomRepository chatRoomRepository;
  private final ChatMessageRepository chatMessageRepository;
  private final ChatRoomUserStateRepository stateRepository;
  private final ChatAccessChecker chatAccessChecker;

  // 일부러 @Transactional을 걸지 않는다.
  // 같은 사람의 첫 읽음이 동시에 오면 새 행 저장이 UNIQUE에 걸리는데, 한 트랜잭션 안이면 그 뒤에 무엇을 해도
  // 롤백만 가능한 상태라 500이 난다. 저장·갱신이 각자 자기 트랜잭션에서 끝나야 위반 뒤에 기존 행을 갱신할 수 있다
  public void markRead(Long roomId, Long userId, Long messageId) {
    ChatRoom room =
        chatRoomRepository
            .findById(roomId)
            .orElseThrow(() -> new BusinessException(ChatErrorCode.ROOM_NOT_FOUND));
    chatAccessChecker.checkReadable(room, userId);
    if (!chatMessageRepository.existsByIdAndRoomId(messageId, roomId)) {
      throw new BusinessException(ChatErrorCode.MESSAGE_NOT_IN_ROOM);
    }
    // 대부분은 이미 행이 있어 여기서 끝난다
    if (stateRepository.markRead(roomId, userId, messageId) > 0) {
      return;
    }
    // 0이면 행이 없거나, 이미 더 뒤까지 읽은 것이다
    if (stateRepository.findByRoomIdAndUserId(roomId, userId).isPresent()) {
      return;
    }
    ChatRoomUserState state = ChatRoomUserState.of(roomId, userId);
    state.markRead(messageId);
    try {
      stateRepository.saveAndFlush(state);
    } catch (DataIntegrityViolationException e) {
      if (!ConstraintViolations.isViolationOf(e, ChatRoomUserState.ROOM_USER_UNIQUE_CONSTRAINT)) {
        throw e;
      }
      // 다른 요청이 같은 행을 먼저 만들었다. 그 행을 앞으로만 갱신한다
      stateRepository.markRead(roomId, userId, messageId);
    }
  }
}
