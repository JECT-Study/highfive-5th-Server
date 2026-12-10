package com.ject.highfive.chat.repository;

import com.ject.highfive.chat.entity.ChatMessageSenderBand;
import java.util.Collection;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ChatMessageSenderBandRepository
    extends JpaRepository<ChatMessageSenderBand, Long> {

  // 메시지 목록 한 페이지의 보낸 팀을 한 번에 읽는다
  List<ChatMessageSenderBand> findAllByMessageIdIn(Collection<Long> messageIds);
}
