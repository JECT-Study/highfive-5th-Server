package com.ject.highfive.chat.repository;

import com.ject.highfive.chat.entity.ChatRoomUserState;
import java.time.LocalDateTime;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

public interface ChatRoomUserStateRepository extends JpaRepository<ChatRoomUserState, Long> {

  Optional<ChatRoomUserState> findByRoomIdAndUserId(Long roomId, Long userId);

  // 읽음 위치는 앞으로만 움직인다. 여러 기기에서 동시에 읽음을 보내도, 늦게 커밋된 이전 값이 덮어쓰지 않는다.
  // 행이 없으면 0을 돌려준다. 그때는 서비스가 새 행을 만든다.
  // 서비스가 트랜잭션 없이 부르므로(ChatRoomUserStateService 참고) 이 쿼리는 자기 트랜잭션에서 실행한다
  @Transactional
  @Modifying
  @Query(
      "update ChatRoomUserState s set s.lastReadMessageId = :messageId"
          + " where s.roomId = :roomId and s.userId = :userId"
          + " and (s.lastReadMessageId is null or s.lastReadMessageId < :messageId)")
  int markRead(
      @Param("roomId") Long roomId,
      @Param("userId") Long userId,
      @Param("messageId") Long messageId);

  // 나가기. 다시 나가면 나간 시각을 새로 기록한다. 행이 없으면 0을 돌려준다. 그때는 서비스가 새 행을 만든다
  @Transactional
  @Modifying
  @Query(
      "update ChatRoomUserState s set s.leftAt = :now"
          + " where s.roomId = :roomId and s.userId = :userId")
  int markLeft(
      @Param("roomId") Long roomId, @Param("userId") Long userId, @Param("now") LocalDateTime now);
}
