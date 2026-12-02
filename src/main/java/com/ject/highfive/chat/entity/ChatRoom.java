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
// 문의방은 두 가지다: 공고 문의(수락·거절 있음), 밴드 프로필 문의(공고 없음, 수락·거절 없음)
@Getter
@Entity
@Table(
    name = "chat_rooms",
    uniqueConstraints = {
      @UniqueConstraint(
          name = ChatRoom.POST_INQUIRER_UNIQUE_CONSTRAINT,
          columnNames = {"recruit_post_id", "inquirer_band_id"}),
      @UniqueConstraint(
          name = ChatRoom.PROFILE_INQUIRER_UNIQUE_CONSTRAINT,
          columnNames = {"profile_target_band_id", "inquirer_band_id"})
    })
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class ChatRoom extends BaseTimeEntity {

  // 같은 공고에 같은 밴드가 두 번 문의하면 이 제약에 걸린다. 동시 요청 처리에서 이름으로 구분한다
  public static final String POST_INQUIRER_UNIQUE_CONSTRAINT = "uk_chat_rooms_post_inquirer";
  // 같은 밴드 프로필에 같은 밴드가 두 번 문의하면 이 제약에 걸린다
  public static final String PROFILE_INQUIRER_UNIQUE_CONSTRAINT = "uk_chat_rooms_profile_inquirer";

  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;

  @Enumerated(EnumType.STRING)
  @Column(nullable = false, length = 20)
  private ChatRoomType type;

  // 공고 문의만 값이 있다. 밴드 프로필 문의는 null
  @Column(name = "recruit_post_id")
  private Long recruitPostId;

  @Column(name = "concert_id")
  private Long concertId;

  // 문의를 받은 밴드: 공고를 올린 밴드 또는 프로필 주인 밴드 (받은 문의 쪽)
  @Column(name = "target_band_id", nullable = false)
  private Long targetBandId;

  // 문의한 밴드 (보낸 문의 쪽)
  @Column(name = "inquirer_band_id", nullable = false)
  private Long inquirerBandId;

  // 밴드 프로필 문의만 target_band_id와 같은 값을 갖는다. 공고 문의는 null.
  // MySQL에 부분 UNIQUE가 없어 이 컬럼의 UNIQUE로 같은 프로필 문의를 하나로 막는다 (Band.activeName과 같은 방식)
  @Column(name = "profile_target_band_id")
  private Long profileTargetBandId;

  // 공고 문의만 값이 있다(PENDING → ACCEPTED·REJECTED). 밴드 프로필 문의는 수락·거절이 없어 null
  @Enumerated(EnumType.STRING)
  @Column(name = "inquiry_status", length = 20)
  private InquiryStatus inquiryStatus;

  // 메시지함 정렬용. 방과 메시지가 서로를 참조하지 않도록 FK 없이 id만 둔다.
  // 동시에 보낸 메시지끼리 @Version 충돌이 나지 않도록 ChatRoomRepository.updateLastMessage로만 바꾼다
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
      Long profileTargetBandId,
      InquiryStatus inquiryStatus) {
    this.type = type;
    this.recruitPostId = recruitPostId;
    this.concertId = concertId;
    this.targetBandId = targetBandId;
    this.inquirerBandId = inquirerBandId;
    this.profileTargetBandId = profileTargetBandId;
    this.inquiryStatus = inquiryStatus;
  }

  // 공고에서 문의하기. 수락·거절을 기다리는 PENDING으로 시작한다
  public static ChatRoom inquiry(
      Long recruitPostId, Long concertId, Long targetBandId, Long inquirerBandId) {
    Objects.requireNonNull(recruitPostId, "recruitPostId");
    checkDifferentBands(targetBandId, inquirerBandId);
    return new ChatRoom(
        ChatRoomType.INQUIRY,
        recruitPostId,
        concertId,
        targetBandId,
        inquirerBandId,
        null,
        InquiryStatus.PENDING);
  }

  // 밴드 프로필에서 문의하기 (공고 없음). 수락·거절이 없다
  public static ChatRoom bandInquiry(Long targetBandId, Long inquirerBandId) {
    checkDifferentBands(targetBandId, inquirerBandId);
    return new ChatRoom(
        ChatRoomType.INQUIRY, null, null, targetBandId, inquirerBandId, targetBandId, null);
  }

  public void accept() {
    checkPending();
    this.inquiryStatus = InquiryStatus.ACCEPTED;
  }

  public void reject() {
    checkPending();
    this.inquiryStatus = InquiryStatus.REJECTED;
  }

  public boolean isBandProfileInquiry() {
    return recruitPostId == null;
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

  private static void checkDifferentBands(Long targetBandId, Long inquirerBandId) {
    Objects.requireNonNull(targetBandId, "targetBandId");
    Objects.requireNonNull(inquirerBandId, "inquirerBandId");
    if (targetBandId.equals(inquirerBandId)) {
      throw new BusinessException(ChatErrorCode.SAME_BAND_INQUIRY);
    }
  }

  // 밴드 프로필 문의는 수락·거절 자체가 없다. 공고 문의는 PENDING일 때만 답할 수 있다
  private void checkPending() {
    if (isBandProfileInquiry()) {
      throw new BusinessException(ChatErrorCode.NOT_ANSWERABLE);
    }
    if (inquiryStatus != InquiryStatus.PENDING) {
      throw new BusinessException(ChatErrorCode.ALREADY_ANSWERED);
    }
  }
}
