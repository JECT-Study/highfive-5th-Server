package com.ject.highfive.chat.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

// 메시지를 보낸 대표자의 팀 (#30). 보낸 시점에 그 방에서 대표자였던 팀을 모두 남긴다.
// 메시지와 같이 고치지 않으므로 생성·수정 시각을 두지 않는다
@Getter
@Entity
@Table(name = "chat_message_sender_bands")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class ChatMessageSenderBand {

  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;

  @Column(name = "message_id", nullable = false)
  private Long messageId;

  @Column(name = "band_id", nullable = false)
  private Long bandId;

  private ChatMessageSenderBand(Long messageId, Long bandId) {
    this.messageId = messageId;
    this.bandId = bandId;
  }

  public static ChatMessageSenderBand of(Long messageId, Long bandId) {
    return new ChatMessageSenderBand(messageId, bandId);
  }
}
