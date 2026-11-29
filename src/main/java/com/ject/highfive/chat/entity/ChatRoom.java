package com.ject.highfive.chat.entity;

import com.ject.highfive.chat.exception.ChatErrorCode;
import com.ject.highfive.global.common.entity.BaseTimeEntity;
import com.ject.highfive.global.exception.BusinessException;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import jakarta.persistence.Version;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Objects;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

// 참여자는 사람이 아니라 밴드다. 볼 수 있는 사람과 입력할 수 있는 사람은 요청마다 밴드 소속으로 계산한다
// 다른 도메인(공고·공연·밴드)은 id로만 참조한다 (Concert.hostBandId와 같은 방식)
@Getter
@Entity
@Table(
    name = "chat_rooms",
    uniqueConstraints =
        @UniqueConstraint(
            name = ChatRoom.POST_INQUIRER_UNIQUE_CONSTRAINT,
            columnNames = {"recruit_post_id", "inquirer_band_id"}))
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class ChatRoom extends BaseTimeEntity {

  // 같은 공고에 같은 밴드가 두 번 문의하면 이 제약에 걸린다. 동시 요청 처리(PR 2)에서 이름으로 구분한다
  public static final String POST_INQUIRER_UNIQUE_CONSTRAINT = "uk_chat_rooms_post_inquirer";

  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;

  @Enumerated(EnumType.STRING)
  @Column(nullable = false, length = 20)
  private ChatRoomType type;

  @Column(name = "recruit_post_id")
  private Long recruitPostId;

  @Column(name = "concert_id")
  private Long concertId;

  // 공고를 올린 밴드 (받은 문의 쪽)
  @Column(name = "target_band_id", nullable = false)
  private Long targetBandId;

  // 문의한 밴드 (보낸 문의 쪽)
  @Column(name = "inquirer_band_id", nullable = false)
  private Long inquirerBandId;

  @Enumerated(EnumType.STRING)
  @Column(name = "inquiry_status", length = 20)
  private InquiryStatus inquiryStatus;

  // 메시지함 정렬용. 방과 메시지가 서로를 참조하지 않도록 FK 없이 id만 둔다
  @Column(name = "last_message_id")
  private Long lastMessageId;

  @Column(name = "last_message_at")
  private LocalDateTime lastMessageAt;

  // 수락·거절이 동시에 두 번 처리되지 않게 막는다
  @Version
  @Column(name = "version", nullable = false)
  private Long version;

  private ChatRoom(
      ChatRoomType type,
      Long recruitPostId,
      Long concertId,
      Long targetBandId,
      Long inquirerBandId,
      InquiryStatus inquiryStatus) {
    this.type = type;
    this.recruitPostId = recruitPostId;
    this.concertId = concertId;
    this.targetBandId = targetBandId;
    this.inquirerBandId = inquirerBandId;
    this.inquiryStatus = inquiryStatus;
  }

  // 공고에서 문의하기. 수락·거절을 기다리는 PENDING으로 시작한다
  public static ChatRoom inquiry(
      Long recruitPostId, Long concertId, Long targetBandId, Long inquirerBandId) {
    Objects.requireNonNull(recruitPostId, "recruitPostId");
    Objects.requireNonNull(targetBandId, "targetBandId");
    Objects.requireNonNull(inquirerBandId, "inquirerBandId");
    if (targetBandId.equals(inquirerBandId)) {
      throw new BusinessException(ChatErrorCode.SAME_BAND_INQUIRY);
    }
    return new ChatRoom(
        ChatRoomType.INQUIRY,
        recruitPostId,
        concertId,
        targetBandId,
        inquirerBandId,
        InquiryStatus.PENDING);
  }

  public void accept() {
    checkPending();
    this.inquiryStatus = InquiryStatus.ACCEPTED;
  }

  public void reject() {
    checkPending();
    this.inquiryStatus = InquiryStatus.REJECTED;
  }

  // 메시지를 저장(persist)한 뒤 불러야 id와 생성 시각이 있다
  public void recordLastMessage(ChatMessage message) {
    this.lastMessageId = message.getId();
    this.lastMessageAt = message.getCreatedAt();
  }

  public List<Long> getBandIds() {
    return List.of(targetBandId, inquirerBandId);
  }

  public boolean hasBand(Long bandId) {
    return targetBandId.equals(bandId) || inquirerBandId.equals(bandId);
  }

  public boolean isTargetBand(Long bandId) {
    return targetBandId.equals(bandId);
  }

  private void checkPending() {
    if (inquiryStatus != InquiryStatus.PENDING) {
      throw new BusinessException(ChatErrorCode.ALREADY_ANSWERED);
    }
  }
}
