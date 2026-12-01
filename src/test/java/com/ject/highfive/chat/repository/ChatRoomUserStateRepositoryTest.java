package com.ject.highfive.chat.repository;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.ject.highfive.band.repository.BandRepository;
import com.ject.highfive.chat.entity.ChatMessage;
import com.ject.highfive.chat.entity.ChatRoom;
import com.ject.highfive.chat.entity.ChatRoomUserState;
import com.ject.highfive.chat.entity.SystemMessageType;
import com.ject.highfive.concert.entity.Concert;
import com.ject.highfive.concert.repository.ConcertRepository;
import com.ject.highfive.recruit.entity.RecruitPost;
import com.ject.highfive.recruit.repository.RecruitPostRepository;
import com.ject.highfive.support.BandFixture;
import com.ject.highfive.support.ConcertFixture;
import com.ject.highfive.support.MySqlRepositoryTest;
import com.ject.highfive.support.RecruitPostFixture;
import com.ject.highfive.user.entity.User;
import com.ject.highfive.user.repository.UserRepository;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.jpa.test.autoconfigure.TestEntityManager;
import org.springframework.dao.DataIntegrityViolationException;

// Flyway(V9)를 적용한 MySQL에 ddl-auto=validate로 뜨므로, 통과하면 SQL과 엔티티가 맞는 것이다.
// 안 읽은 수 쿼리(연관관계 없는 left join)가 MySQL에서 맞게 도는지도 여기서 확인한다
@MySqlRepositoryTest
class ChatRoomUserStateRepositoryTest {

  // 메시지의 보낸 밴드. chat_messages.sender_band_id에는 FK가 없어 아무 값이나 쓴다
  private static final Long ANY_BAND_ID = 1L;

  @Autowired ChatRoomUserStateRepository stateRepository;
  @Autowired ChatRoomRepository chatRoomRepository;
  @Autowired ChatMessageRepository chatMessageRepository;
  @Autowired ConcertRepository concertRepository;
  @Autowired RecruitPostRepository recruitPostRepository;
  @Autowired BandRepository bandRepository;
  @Autowired UserRepository userRepository;
  @Autowired TestEntityManager em;

  private ChatRoom room;
  private Long roomId;
  private Long userId;

  // FK 때문에 밴드·공연·공고·채팅방·회원을 실제로 저장한다
  @BeforeEach
  void setUp() {
    Long hostBandId = bandRepository.saveAndFlush(BandFixture.band()).getId();
    Long inquirerBandId = bandRepository.saveAndFlush(BandFixture.band()).getId();
    Concert concert = concertRepository.saveAndFlush(ConcertFixture.concert(hostBandId));
    RecruitPost post = recruitPostRepository.saveAndFlush(RecruitPostFixture.recruitPost(concert));
    room =
        chatRoomRepository.saveAndFlush(
            ChatRoom.inquiry(post.getId(), concert.getId(), hostBandId, inquirerBandId));
    roomId = room.getId();
    userId = userRepository.saveAndFlush(User.signUp()).getId();
  }

  @Test
  @DisplayName("방과 회원으로 상태를 찾는다")
  void findByRoomIdAndUserId() {
    ChatRoomUserState state = ChatRoomUserState.of(roomId, userId);
    state.markRead(7L);
    stateRepository.saveAndFlush(state);
    em.clear();

    ChatRoomUserState found = stateRepository.findByRoomIdAndUserId(roomId, userId).orElseThrow();
    assertThat(found.getLastReadMessageId()).isEqualTo(7L);
    assertThat(found.getLeftAt()).isNull();
  }

  @Test
  @DisplayName("한 사람의 상태는 방마다 하나뿐이다")
  void uniqueRoomUser() {
    stateRepository.saveAndFlush(ChatRoomUserState.of(roomId, userId));

    assertThatThrownBy(() -> stateRepository.saveAndFlush(ChatRoomUserState.of(roomId, userId)))
        .isInstanceOf(DataIntegrityViolationException.class);
  }

  @Test
  @DisplayName("없는 회원의 상태는 저장할 수 없다 (FK)")
  void userForeignKey() {
    assertThatThrownBy(
            () -> stateRepository.saveAndFlush(ChatRoomUserState.of(roomId, Long.MAX_VALUE)))
        .isInstanceOf(DataIntegrityViolationException.class);
  }

  @Test
  @DisplayName("벌크 읽음 처리는 앞으로만 움직이고, 행이 없으면 0을 돌려준다")
  void markReadForwardOnly() {
    assertThat(stateRepository.markRead(roomId, userId, 5L)).isZero();

    stateRepository.saveAndFlush(ChatRoomUserState.of(roomId, userId));
    assertThat(stateRepository.markRead(roomId, userId, 10L)).isEqualTo(1);
    assertThat(stateRepository.markRead(roomId, userId, 5L)).isZero();
    em.clear();

    assertThat(stateRepository.findByRoomIdAndUserId(roomId, userId).orElseThrow())
        .extracting(ChatRoomUserState::getLastReadMessageId)
        .isEqualTo(10L);
  }

  @Test
  @DisplayName("안 읽은 수: 읽은 위치 뒤의 다른 사람 메시지와 시스템 메시지를 방별로 센다")
  void countUnreadByRoomIds() {
    Long otherUserId = userRepository.saveAndFlush(User.signUp()).getId();
    final ChatMessage first =
        chatMessageRepository.saveAndFlush(ChatMessage.text(room, otherUserId, ANY_BAND_ID, "하나"));
    chatMessageRepository.saveAndFlush(ChatMessage.text(room, otherUserId, ANY_BAND_ID, "둘"));
    chatMessageRepository.saveAndFlush(ChatMessage.text(room, userId, ANY_BAND_ID, "내 메시지"));
    chatMessageRepository.saveAndFlush(ChatMessage.system(room, SystemMessageType.ACCEPTED));

    // 읽음 상태가 없으면 내 메시지를 뺀 전부
    assertThat(chatMessageRepository.countUnreadByRoomIds(List.of(roomId), userId))
        .singleElement()
        .extracting(UnreadCount::getUnreadCount)
        .isEqualTo(3L);

    ChatRoomUserState state = ChatRoomUserState.of(roomId, userId);
    state.markRead(first.getId());
    stateRepository.saveAndFlush(state);

    // 첫 메시지까지 읽었으니 "둘"과 시스템 메시지만 남는다
    assertThat(chatMessageRepository.countUnreadByRoomIds(List.of(roomId), userId))
        .singleElement()
        .extracting(UnreadCount::getUnreadCount)
        .isEqualTo(2L);
  }
}
