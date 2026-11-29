package com.ject.highfive.chat.repository;

import com.ject.highfive.chat.entity.ChatMessage;
import org.springframework.data.jpa.repository.JpaRepository;

// 커서 조회(before id)는 메시지 조회 API(PR 2)에서 추가한다
public interface ChatMessageRepository extends JpaRepository<ChatMessage, Long> {}
