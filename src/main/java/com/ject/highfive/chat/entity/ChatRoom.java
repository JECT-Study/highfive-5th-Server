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
// 방은 세 가지다
// - 공고 문의: 두 밴드, 수락·거절 있음
// - 밴드 프로필 문의: 두 밴드, 공고·수락·거절 없음
// - 공연 채팅: 공연마다 하나, 참여 밴드는 concert_teams의 JOINED 팀 (ChatRoomParticipants)
@Getter
@Entity
@Table(
    name = "chat_rooms",
    uniqueConstraints = {
      @UniqueConstraint(
          name = ChatRoom.POST_INQUIRER_UNIQUE_CONSTRAINT,
          columnNames = {"open_recruit_post_id", "inquirer_band_id"}),
      @UniqueConstraint(
          name = ChatRoom.PROFILE_INQUIRER_UNIQUE_CONSTRAINT,
          columnNames = {"profile_target_band_id", "inquirer_band_id"}),
      @UniqueConstraint(
          name = ChatRoom.CONCERT_ROOM_UNIQUE_CONSTRAINT,
          columnNames = "concert_room_concert_id")
    })
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class ChatRoom extends BaseTimeEntity {

  // 같은 공고에 같은 밴드의 열린 문의방이 두 개 생기면 이 제약에 걸린다. 동시 요청 처리에서 이름으로 구분한다
  public static final String POST_INQUIRER_UNIQUE_CONSTRAINT = "uk_chat_rooms_open_post_inquirer";
  // 같은 밴드 프로필에 같은 밴드의 열린 문의방이 두 개 생기면 이 제약에 걸린다
  public static final String PROFILE_INQUIRER_UNIQUE_CONSTRAINT = "uk_chat_rooms_profile_inquirer";
  // 같은 공연에 공연 채팅방을 두 번 만들면 이 제약에 걸린다
  public static final String CONCERT_ROOM_UNIQUE_CONSTRAINT = "uk_chat_rooms_concert_room";

  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;

  @Enumerated(EnumType.STRING)
  @Column(nullable = false, length = 20)
  private ChatRoomType type;

  // 공고 문의만 값이 있다
  @Column(name = "recruit_post_id")
  private Long recruitPostId;

  // 열린 공고 문의방만 recruit_post_id와 같은 값을 갖고, 한쪽이라도 나가면(닫힌 방) NULL이 된다 (#22).
  // MySQL에 부분 UNIQUE가 없어 이 컬럼의 UNIQUE로 같은 공고·같은 밴드의 열린 방을 하나로 막는다.
  // 닫힌 방은 여럿이어도 되므로 다시 문의하면 새 방을 만들 수 있다 (recruit_posts.active_concert_id와 같은 방식)
  @Column(name = "open_recruit_post_id")
  private Long openRecruitPostId;

  // 공고 문의(공고의 공연)와 공연 채팅방에 값이 있다
  @Column(name = "concert_id")
  private Long concertId;

  // 문의방에서 문의를 받은 밴드: 공고를 올린 밴드 또는 프로필 주인 밴드 (받은 문의 쪽). 공연 채팅방은 null
  @Column(name = "target_band_id")
  private Long targetBandId;

  // 문의방에서 문의한 밴드 (보낸 문의 쪽). 공연 채팅방은 null
  @Column(name = "inquirer_band_id")
  private Long inquirerBandId;

  // 열린 밴드 프로필 문의방만 target_band_id와 같은 값을 갖고, 한쪽이라도 나가면 NULL이 된다 (#22).
  // MySQL에 부분 UNIQUE가 없어 이 컬럼의 UNIQUE로 같은 프로필의 열린 문의를 하나로 막는다 (Band.activeName과 같은 방식)
  @Column(name = "profile_target_band_id")
  private Long profileTargetBandId;

  // 공연 채팅방만 concert_id와 같은 값을 갖는다. 이 컬럼의 UNIQUE로 공연당 방 하나를 막는다
  @Column(name = "concert_room_concert_id")
  private Long concertRoomConcertId;

  // 공고 문의만 값이 있다(PENDING → ACCEPTED·REJECTED). 나머지 방은 수락·거절이 없어 null
  @Enumerated(EnumType.STRING)
  @Column(name = "inquiry_status", length = 20)
  private InquiryStatus inquiryStatus;

  // 메시지함 정렬용. 방과 메시지가 서로를 참조하지 않도록 FK 없이 id만 둔다.
  // 동시에 보낸 메시지끼리 @Version 충돌이 나지 않도록 ChatRoomRepository.updateLastMessage로만 바꾼다
  @Column(name = "last_message_id")
  private Long lastMessageId;

  @Column(name = "last_message_at")
  private LocalDateTime lastMessageAt;

  // 문의방에서 그 밴드 쪽이 나간 시각 (#22). 사람이 아니라 밴드 쪽에 저장해 대표자가 바뀌어도 이어진다.
  // ChatRoomRepository.markTargetLeft·markInquirerLeft로만 바꾼다. 공연 채팅방은 사람마다 나가므로 늘 null
  @Column(name = "target_left_at")
  private LocalDateTime targetLeftAt;

  @Column(name = "inquirer_left_at")
  private LocalDateTime inquirerLeftAt;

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
      Long concertRoomConcertId,
      InquiryStatus inquiryStatus) {
    this.type = type;
    this.recruitPostId = recruitPostId;
    this.openRecruitPostId = recruitPostId;
    this.concertId = concertId;
    this.targetBandId = targetBandId;
    this.inquirerBandId = inquirerBandId;
    this.profileTargetBandId = profileTargetBandId;
    this.concertRoomConcertId = concertRoomConcertId;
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
        null,
        InquiryStatus.PENDING);
  }

  // 밴드 프로필에서 문의하기 (공고 없음). 수락·거절이 없다
  public static ChatRoom bandInquiry(Long targetBandId, Long inquirerBandId) {
    checkDifferentBands(targetBandId, inquirerBandId);
    return new ChatRoom(
        ChatRoomType.INQUIRY, null, null, targetBandId, inquirerBandId, targetBandId, null, null);
  }

  // 공연 채팅방. 참여 밴드는 방에 두지 않고 concert_teams에서 계산한다
  public static ChatRoom concertRoom(Long concertId) {
    Objects.requireNonNull(concertId, "concertId");
    return new ChatRoom(ChatRoomType.CONCERT, null, concertId, null, null, null, concertId, null);
  }

  public void accept() {
    checkPending();
    this.inquiryStatus = InquiryStatus.ACCEPTED;
  }

  public void reject() {
    checkPending();
    this.inquiryStatus = InquiryStatus.REJECTED;
  }

  public boolean isConcertRoom() {
    return type == ChatRoomType.CONCERT;
  }

  public boolean isBandProfileInquiry() {
    return type == ChatRoomType.INQUIRY && recruitPostId == null;
  }

  // 수락·거절이 있는 방은 공고 문의뿐이다
  public boolean isAnswerable() {
    return type == ChatRoomType.INQUIRY && recruitPostId != null;
  }

  // 문의방의 두 밴드. 공연 채팅방은 참여 밴드가 바뀌므로 빈 목록이다(ChatRoomParticipants로 구한다)
  public List<Long> getBandIds() {
    if (isConcertRoom()) {
      return List.of();
    }
    return List.of(targetBandId, inquirerBandId);
  }

  public boolean isTargetBand(Long bandId) {
    return Objects.equals(targetBandId, bandId);
  }

  // 문의방에서 그 밴드 쪽이 나갔는지. 공연 채팅방은 사람마다 나가므로 늘 false
  public boolean hasLeft(Long bandId) {
    if (isConcertRoom()) {
      return false;
    }
    if (Objects.equals(targetBandId, bandId)) {
      return targetLeftAt != null;
    }
    if (Objects.equals(inquirerBandId, bandId)) {
      return inquirerLeftAt != null;
    }
    return false;
  }

  // 문의방에서 한쪽이라도 나갔으면 닫힌 방이다 (#22). 남은 쪽은 이전 대화만 볼 수 있고 보내기·수락·거절은 할 수 없다.
  // 공연 채팅방은 사람마다 나가므로 늘 false
  public boolean isClosed() {
    return targetLeftAt != null || inquirerLeftAt != null;
  }

  private static void checkDifferentBands(Long targetBandId, Long inquirerBandId) {
    Objects.requireNonNull(targetBandId, "targetBandId");
    Objects.requireNonNull(inquirerBandId, "inquirerBandId");
    if (targetBandId.equals(inquirerBandId)) {
      throw new BusinessException(ChatErrorCode.SAME_BAND_INQUIRY);
    }
  }

  // 공고 문의만 수락·거절이 있고, PENDING일 때만 답할 수 있다
  private void checkPending() {
    if (!isAnswerable()) {
      throw new BusinessException(ChatErrorCode.NOT_ANSWERABLE);
    }
    if (inquiryStatus != InquiryStatus.PENDING) {
      throw new BusinessException(ChatErrorCode.ALREADY_ANSWERED);
    }
  }
}
