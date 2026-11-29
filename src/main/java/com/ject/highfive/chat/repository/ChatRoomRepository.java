package com.ject.highfive.chat.repository;

import com.ject.highfive.chat.entity.ChatRoom;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ChatRoomRepository extends JpaRepository<ChatRoom, Long> {

  // 이미 문의한 공고면 기존 방으로 보낸다 (문의 채팅 비고)
  Optional<ChatRoom> findByRecruitPostIdAndInquirerBandId(Long recruitPostId, Long inquirerBandId);
}
