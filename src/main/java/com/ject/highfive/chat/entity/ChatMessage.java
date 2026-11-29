package com.ject.highfive.chat.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EntityListeners;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.time.LocalDateTime;
import java.util.Objects;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.jpa.domain.support.AuditingEntityListener;

// 메시지는 고치지 않아 updated_at이 없다. 그래서 BaseTimeEntity를 쓰지 않고 생성 시각만 둔다
// 작성자는 sender_user_id로 남겨, 대표자가 바뀌어도 이전 메시지의 작성자는 그대로다
@Getter
@Entity
@Table(name = "chat_messages")
@EntityListeners(AuditingEntityListener.class)
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class ChatMessage {

  public static final int CONTENT_MAX_LENGTH = 1000;

  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;

  @ManyToOne(fetch = FetchType.LAZY, optional = false)
  @JoinColumn(name = "room_id", nullable = false)
  private ChatRoom room;

  @Enumerated(EnumType.STRING)
  @Column(nullable = false, length = 20)
  private ChatMessageType type;

  @Enumerated(EnumType.STRING)
  @Column(name = "system_type", length = 20)
  private SystemMessageType systemType;

  @Column(name = "sender_user_id")
  private Long senderUserId;

  // 한 사람이 양쪽 밴드의 대표자일 수 있어 어느 밴드로 보냈는지 남긴다
  @Column(name = "sender_band_id")
  private Long senderBandId;

  // 시스템 메시지는 문구를 클라이언트가 만들어 비어 있다
  @Column(name = "content", length = CONTENT_MAX_LENGTH)
  private String content;

  @CreatedDate
  @Column(name = "created_at", nullable = false, updatable = false)
  private LocalDateTime createdAt;

  private ChatMessage(
      ChatRoom room,
      ChatMessageType type,
      SystemMessageType systemType,
      Long senderUserId,
      Long senderBandId,
      String content) {
    this.room = room;
    this.type = type;
    this.systemType = systemType;
    this.senderUserId = senderUserId;
    this.senderBandId = senderBandId;
    this.content = content;
  }

  public static ChatMessage text(
      ChatRoom room, Long senderUserId, Long senderBandId, String content) {
    Objects.requireNonNull(room, "room");
    Objects.requireNonNull(senderUserId, "senderUserId");
    Objects.requireNonNull(senderBandId, "senderBandId");
    if (content == null || content.isBlank() || content.length() > CONTENT_MAX_LENGTH) {
      throw new IllegalArgumentException("메시지는 1~" + CONTENT_MAX_LENGTH + "자여야 합니다.");
    }
    return new ChatMessage(room, ChatMessageType.TEXT, null, senderUserId, senderBandId, content);
  }

  public static ChatMessage system(ChatRoom room, SystemMessageType systemType) {
    Objects.requireNonNull(room, "room");
    Objects.requireNonNull(systemType, "systemType");
    return new ChatMessage(room, ChatMessageType.SYSTEM, systemType, null, null, null);
  }
}
