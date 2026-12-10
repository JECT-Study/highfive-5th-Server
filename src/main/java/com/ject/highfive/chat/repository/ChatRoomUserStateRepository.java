package com.ject.highfive.chat.repository;

import com.ject.highfive.chat.entity.ChatRoomUserState;
import java.time.LocalDateTime;
import java.util.Collection;
import java.util.Optional;
import java.util.Set;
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

  // 알림 끄기·켜기. 행이 없으면 0을 돌려준다. 그때는 서비스가 새 행을 만든다
  @Transactional
  @Modifying
  @Query(
      "update ChatRoomUserState s set s.muted = :muted"
          + " where s.roomId = :roomId and s.userId = :userId")
  int markMuted(
      @Param("roomId") Long roomId, @Param("userId") Long userId, @Param("muted") boolean muted);

  // 메시지함 한 페이지에서 내가 알림을 끈 방
  @Query(
      "select s.roomId from ChatRoomUserState s"
          + " where s.userId = :userId and s.roomId in :roomIds and s.muted = true")
  Set<Long> findMutedRoomIds(
      @Param("userId") Long userId, @Param("roomIds") Collection<Long> roomIds);

  // 새 메시지 푸시: 이 방의 알림을 끈 사람 (#22)
  @Query(
      "select s.userId from ChatRoomUserState s"
          + " where s.roomId = :roomId and s.userId in :userIds and s.muted = true")
  Set<Long> findMutedUserIds(
      @Param("roomId") Long roomId, @Param("userIds") Collection<Long> userIds);

  // 차단한 방 숨기기. 행이 없으면 0을 돌려준다. 그때는 서비스가 새 행을 만든다
  @Transactional
  @Modifying
  @Query(
      "update ChatRoomUserState s set s.blocked = true"
          + " where s.roomId = :roomId and s.userId = :userId")
  int markBlocked(@Param("roomId") Long roomId, @Param("userId") Long userId);

  // 새 메시지 푸시: 이 방에서 상대를 차단한 사람
  @Query(
      "select s.userId from ChatRoomUserState s"
          + " where s.roomId = :roomId and s.userId in :userIds and s.blocked = true")
  Set<Long> findBlockedUserIds(
      @Param("roomId") Long roomId, @Param("userIds") Collection<Long> userIds);

  // 공연 채팅방을 나갔는지 (#22). 나간 사람은 방을 다시 볼 수 없다
  boolean existsByRoomIdAndUserIdAndLeftAtIsNotNull(Long roomId, Long userId);

  // 새 메시지 푸시: 이 공연 채팅방을 나간 사람 (#22)
  @Query(
      "select s.userId from ChatRoomUserState s"
          + " where s.roomId = :roomId and s.userId in :userIds and s.leftAt is not null")
  Set<Long> findLeftUserIds(
      @Param("roomId") Long roomId, @Param("userIds") Collection<Long> userIds);
}
