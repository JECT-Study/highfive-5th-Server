package com.ject.highfive.chat.entity;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class ChatMessageTest {

  private final ChatRoom room = ChatRoom.inquiry(100L, 200L, 1L, 2L);

  @Test
  @DisplayName("대표자 변경 안내는 보낸 사람 없이 대상 밴드와 새 대표자를 갖는 시스템 메시지다")
  void leaderChanged() {
    ChatMessage message = ChatMessage.leaderChanged(room, 2L, 7L);

    assertThat(message.getType()).isEqualTo(ChatMessageType.SYSTEM);
    assertThat(message.getSystemType()).isEqualTo(SystemMessageType.LEADER_CHANGED);
    assertThat(message.getSubjectBandId()).isEqualTo(2L);
    assertThat(message.getSubjectUserId()).isEqualTo(7L);
    assertThat(message.getSenderUserId()).isNull();
    assertThat(message.getSenderBandId()).isNull();
    assertThat(message.getContent()).isNull();
  }

  @Test
  @DisplayName("수락·거절 시스템 메시지와 일반 메시지에는 대상이 없다")
  void otherMessagesHaveNoSubject() {
    ChatMessage system = ChatMessage.system(room, SystemMessageType.ACCEPTED);
    ChatMessage text = ChatMessage.text(room, 7L, 2L, "안녕하세요");

    assertThat(system.getSubjectUserId()).isNull();
    assertThat(system.getSubjectBandId()).isNull();
    assertThat(text.getSubjectUserId()).isNull();
    assertThat(text.getSubjectBandId()).isNull();
  }
}
