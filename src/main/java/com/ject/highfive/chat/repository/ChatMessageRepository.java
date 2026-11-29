package com.ject.highfive.chat.repository;

import com.ject.highfive.chat.entity.ChatMessage;
import java.util.List;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ChatMessageRepository extends JpaRepository<ChatMessage, Long> {

  // 메시지 목록 첫 페이지. 최신순. (room_id, id) 인덱스를 쓴다
  List<ChatMessage> findByRoomIdOrderByIdDesc(Long roomId, Pageable pageable);

  // 위로 스크롤: 커서(before)보다 이전 메시지
  List<ChatMessage> findByRoomIdAndIdLessThanOrderByIdDesc(
      Long roomId, Long before, Pageable pageable);
}
