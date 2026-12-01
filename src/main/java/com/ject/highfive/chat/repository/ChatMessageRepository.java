package com.ject.highfive.chat.repository;

import com.ject.highfive.chat.entity.ChatMessage;
import java.util.Collection;
import java.util.List;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ChatMessageRepository extends JpaRepository<ChatMessage, Long> {

  // 메시지 목록 첫 페이지. 최신순. (room_id, id) 인덱스를 쓴다
  List<ChatMessage> findByRoomIdOrderByIdDesc(Long roomId, Pageable pageable);

  // 위로 스크롤: 커서(before)보다 이전 메시지
  List<ChatMessage> findByRoomIdAndIdLessThanOrderByIdDesc(
      Long roomId, Long before, Pageable pageable);

  // 읽음 처리: 보낸 메시지 id가 이 방의 메시지인지
  boolean existsByIdAndRoomId(Long id, Long roomId);

  // 메시지함 한 페이지의 방별 안 읽은 수. 방마다 따로 세지 않고 한 번에 센다.
  // 내가 읽은 위치 뒤의 메시지 중 내가 보내지 않은 것(시스템 메시지 포함). 안 읽은 메시지가 없는 방은 결과에 없다
  @Query(
      "select m.room.id as roomId, count(m) as unreadCount from ChatMessage m"
          + " left join ChatRoomUserState s on s.roomId = m.room.id and s.userId = :userId"
          + " where m.room.id in :roomIds"
          + " and m.id > coalesce(s.lastReadMessageId, 0L)"
          + " and (m.senderUserId is null or m.senderUserId <> :userId)"
          + " group by m.room.id")
  List<UnreadCount> countUnreadByRoomIds(
      @Param("roomIds") Collection<Long> roomIds, @Param("userId") Long userId);
}
