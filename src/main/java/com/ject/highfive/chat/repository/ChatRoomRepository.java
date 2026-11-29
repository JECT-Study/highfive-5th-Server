package com.ject.highfive.chat.repository;

import com.ject.highfive.chat.entity.ChatRoom;
import java.time.LocalDateTime;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ChatRoomRepository extends JpaRepository<ChatRoom, Long> {

  // 이미 문의한 공고면 기존 방으로 보낸다 (문의 채팅 비고)
  Optional<ChatRoom> findByRecruitPostIdAndInquirerBandId(Long recruitPostId, Long inquirerBandId);

  // 벌크 UPDATE는 @Version을 확인하지도 올리지도 않아, 같은 방에 동시에 보낸 메시지끼리 충돌하지 않는다.
  // 늦게 커밋된 이전 메시지가 더 최근 메시지를 덮어쓰지 않도록 id가 더 클 때만 바꾼다
  @Modifying
  @Query(
      "update ChatRoom r set r.lastMessageId = :messageId, r.lastMessageAt = :createdAt"
          + " where r.id = :roomId and (r.lastMessageId is null or r.lastMessageId < :messageId)")
  int updateLastMessage(
      @Param("roomId") Long roomId,
      @Param("messageId") Long messageId,
      @Param("createdAt") LocalDateTime createdAt);
}
