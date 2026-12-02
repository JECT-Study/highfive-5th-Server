package com.ject.highfive.chat.entity;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.ject.highfive.chat.exception.ChatErrorCode;
import com.ject.highfive.global.exception.BusinessException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class ChatRoomTest {

  private ChatRoom pendingRoom() {
    return ChatRoom.inquiry(100L, 200L, 1L, 2L);
  }

  @Test
  @DisplayName("공고 문의방은 PENDING으로 시작한다")
  void inquiryStartsPending() {
    ChatRoom room = pendingRoom();

    assertThat(room.getType()).isEqualTo(ChatRoomType.INQUIRY);
    assertThat(room.getInquiryStatus()).isEqualTo(InquiryStatus.PENDING);
    assertThat(room.getBandIds()).containsExactly(1L, 2L);
  }

  @Test
  @DisplayName("공고를 올린 밴드와 같은 밴드로는 문의방을 만들 수 없다")
  void sameBandInquiry() {
    assertThatThrownBy(() -> ChatRoom.inquiry(100L, 200L, 1L, 1L))
        .isInstanceOf(BusinessException.class)
        .extracting("errorCode")
        .isEqualTo(ChatErrorCode.SAME_BAND_INQUIRY);
  }

  @Test
  @DisplayName("PENDING이면 수락·거절할 수 있다")
  void acceptAndReject() {
    ChatRoom accepted = pendingRoom();
    accepted.accept();
    ChatRoom rejected = pendingRoom();
    rejected.reject();

    assertThat(accepted.getInquiryStatus()).isEqualTo(InquiryStatus.ACCEPTED);
    assertThat(rejected.getInquiryStatus()).isEqualTo(InquiryStatus.REJECTED);
  }

  @Test
  @DisplayName("이미 답한 문의는 다시 수락·거절할 수 없다")
  void alreadyAnswered() {
    ChatRoom room = pendingRoom();
    room.accept();

    assertThatThrownBy(room::accept)
        .isInstanceOf(BusinessException.class)
        .extracting("errorCode")
        .isEqualTo(ChatErrorCode.ALREADY_ANSWERED);
    assertThatThrownBy(room::reject)
        .isInstanceOf(BusinessException.class)
        .extracting("errorCode")
        .isEqualTo(ChatErrorCode.ALREADY_ANSWERED);
  }

  @Test
  @DisplayName("방의 두 밴드만 hasBand가 참이다")
  void hasBand() {
    ChatRoom room = pendingRoom();

    assertThat(room.isTargetBand(1L)).isTrue();
    assertThat(room.isTargetBand(2L)).isFalse();
  }

  @Test
  @DisplayName("밴드 프로필 문의는 공고·공연·수락 상태 없이 만들어진다")
  void bandInquiry() {
    ChatRoom room = ChatRoom.bandInquiry(1L, 2L);

    assertThat(room.isBandProfileInquiry()).isTrue();
    assertThat(room.getType()).isEqualTo(ChatRoomType.INQUIRY);
    assertThat(room.getRecruitPostId()).isNull();
    assertThat(room.getConcertId()).isNull();
    assertThat(room.getInquiryStatus()).isNull();
    assertThat(room.getTargetBandId()).isEqualTo(1L);
    assertThat(room.getProfileTargetBandId()).isEqualTo(1L);
    assertThat(room.getBandIds()).containsExactly(1L, 2L);
  }

  @Test
  @DisplayName("공고 문의는 프로필 문의가 아니고 profileTargetBandId가 비어 있다")
  void postInquiryIsNotBandProfileInquiry() {
    ChatRoom room = ChatRoom.inquiry(100L, 200L, 1L, 2L);

    assertThat(room.isBandProfileInquiry()).isFalse();
    assertThat(room.getProfileTargetBandId()).isNull();
  }

  @Test
  @DisplayName("우리 밴드 프로필에는 문의할 수 없다")
  void bandInquirySameBand() {
    assertThatThrownBy(() -> ChatRoom.bandInquiry(1L, 1L))
        .isInstanceOf(BusinessException.class)
        .extracting("errorCode")
        .isEqualTo(ChatErrorCode.SAME_BAND_INQUIRY);
  }

  @Test
  @DisplayName("밴드 프로필 문의는 수락·거절할 수 없다 (CHAT_008)")
  void bandInquiryNotAnswerable() {
    ChatRoom room = ChatRoom.bandInquiry(1L, 2L);

    assertThatThrownBy(room::accept)
        .isInstanceOf(BusinessException.class)
        .extracting("errorCode")
        .isEqualTo(ChatErrorCode.NOT_ANSWERABLE);
    assertThatThrownBy(room::reject)
        .isInstanceOf(BusinessException.class)
        .extracting("errorCode")
        .isEqualTo(ChatErrorCode.NOT_ANSWERABLE);
  }

  @Test
  @DisplayName("공연 채팅방은 공연마다 하나이고, 두 밴드·공고·수락 상태가 없다")
  void concertRoom() {
    ChatRoom room = ChatRoom.concertRoom(300L);

    assertThat(room.isConcertRoom()).isTrue();
    assertThat(room.getType()).isEqualTo(ChatRoomType.CONCERT);
    assertThat(room.getConcertId()).isEqualTo(300L);
    assertThat(room.getConcertRoomConcertId()).isEqualTo(300L);
    assertThat(room.getTargetBandId()).isNull();
    assertThat(room.getInquirerBandId()).isNull();
    assertThat(room.getInquiryStatus()).isNull();
    assertThat(room.getBandIds()).isEmpty();
    assertThat(room.isBandProfileInquiry()).isFalse();
    assertThat(room.isAnswerable()).isFalse();
  }

  @Test
  @DisplayName("공연 채팅방은 수락·거절할 수 없다 (CHAT_008)")
  void concertRoomNotAnswerable() {
    ChatRoom room = ChatRoom.concertRoom(300L);

    assertThatThrownBy(room::accept)
        .isInstanceOf(BusinessException.class)
        .extracting("errorCode")
        .isEqualTo(ChatErrorCode.NOT_ANSWERABLE);
  }
}
