package com.ject.highfive.chat.entity;

import com.ject.highfive.global.common.entity.BaseTimeEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import java.time.LocalDateTime;
import java.util.Objects;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

// 채팅방의 사용자별 상태: 어디까지 읽었는지, 나갔는지.
// 방과 회원은 id로만 참조한다 (ChatRoom이 밴드를 id로 참조하는 것과 같은 방식)
@Getter
@Entity
@Table(
    name = "chat_room_user_states",
    uniqueConstraints =
        @UniqueConstraint(
            name = ChatRoomUserState.ROOM_USER_UNIQUE_CONSTRAINT,
            columnNames = {"room_id", "user_id"}))
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class ChatRoomUserState extends BaseTimeEntity {

  // 같은 사람의 첫 읽음·나가기가 동시에 오면 이 제약에 걸린다. 서비스가 이름으로 구분해 다시 처리한다
  public static final String ROOM_USER_UNIQUE_CONSTRAINT = "uk_chat_room_user_states_room_user";

  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;

  @Column(name = "room_id", nullable = false)
  private Long roomId;

  @Column(name = "user_id", nullable = false)
  private Long userId;

  @Column(name = "last_read_message_id")
  private Long lastReadMessageId;

  @Column(name = "left_at")
  private LocalDateTime leftAt;

  // 이 방의 새 메시지 푸시를 받지 않는다 (#22, #57). 메시지함에는 그대로 보이고 안 읽은 수도 센다
  @Column(name = "muted", nullable = false)
  private boolean muted;

  // 이 방에서 상대 대표자를 차단했다 (#60). 메시지함에서 숨기고 새 메시지 푸시도 보내지 않는다. 해제는 MVP 제외
  @Column(name = "blocked", nullable = false)
  private boolean blocked;

  private ChatRoomUserState(Long roomId, Long userId) {
    this.roomId = Objects.requireNonNull(roomId, "roomId");
    this.userId = Objects.requireNonNull(userId, "userId");
  }

  public static ChatRoomUserState of(Long roomId, Long userId) {
    return new ChatRoomUserState(roomId, userId);
  }

  // 읽음 위치는 앞으로만 움직인다. 늦게 온 이전 요청이 되돌리지 못하게 한다.
  // 이미 있는 행은 동시 요청끼리 덮어쓰지 않도록 리포지토리의 벌크 UPDATE(markRead)로 바꾼다
  public void markRead(Long messageId) {
    Objects.requireNonNull(messageId, "messageId");
    if (lastReadMessageId == null || messageId > lastReadMessageId) {
      this.lastReadMessageId = messageId;
    }
  }

  // 시각은 서비스가 Clock으로 정해 넘긴다. 엔티티는 빈(Clock)에 의존하지 않는다
  public void leave(LocalDateTime now) {
    this.leftAt = Objects.requireNonNull(now, "now");
  }

  // 같은 공고에 다시 문의하면 메시지함에 다시 보인다
  public void returnToList() {
    this.leftAt = null;
  }

  public void changeMuted(boolean muted) {
    this.muted = muted;
  }

  public void block() {
    this.blocked = true;
  }
}
