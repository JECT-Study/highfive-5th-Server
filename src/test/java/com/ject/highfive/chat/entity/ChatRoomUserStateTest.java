package com.ject.highfive.chat.entity;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDateTime;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class ChatRoomUserStateTest {

  @Test
  @DisplayName("처음에는 아무것도 읽지 않았고 나가지 않았다")
  void initialState() {
    ChatRoomUserState state = ChatRoomUserState.of(1L, 2L);

    assertThat(state.getLastReadMessageId()).isNull();
    assertThat(state.getLeftAt()).isNull();
  }

  @Test
  @DisplayName("읽음 위치는 앞으로만 움직인다")
  void markReadForwardOnly() {
    ChatRoomUserState state = ChatRoomUserState.of(1L, 2L);

    state.markRead(10L);
    state.markRead(5L);
    assertThat(state.getLastReadMessageId()).isEqualTo(10L);

    state.markRead(12L);
    assertThat(state.getLastReadMessageId()).isEqualTo(12L);
  }

  @Test
  @DisplayName("나가면 나간 시각이 남고, 목록으로 돌아오면 지워진다")
  void leaveAndReturn() {
    ChatRoomUserState state = ChatRoomUserState.of(1L, 2L);
    LocalDateTime now = LocalDateTime.of(2026, 12, 1, 10, 0);

    state.leave(now);
    assertThat(state.getLeftAt()).isEqualTo(now);

    state.returnToList();
    assertThat(state.getLeftAt()).isNull();
  }

  @Test
  @DisplayName("처음에는 알림이 켜져 있고, 끄고 켤 수 있다")
  void changeMuted() {
    ChatRoomUserState state = ChatRoomUserState.of(1L, 2L);
    assertThat(state.isMuted()).isFalse();

    state.changeMuted(true);
    assertThat(state.isMuted()).isTrue();

    state.changeMuted(false);
    assertThat(state.isMuted()).isFalse();
  }
}
