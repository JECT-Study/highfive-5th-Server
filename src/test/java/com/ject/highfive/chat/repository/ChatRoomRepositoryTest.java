package com.ject.highfive.chat.repository;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.ject.highfive.chat.entity.ChatMessage;
import com.ject.highfive.chat.entity.ChatMessageType;
import com.ject.highfive.chat.entity.ChatRoom;
import com.ject.highfive.chat.entity.SystemMessageType;
import com.ject.highfive.concert.entity.Concert;
import com.ject.highfive.concert.repository.ConcertRepository;
import com.ject.highfive.recruit.entity.RecruitPost;
import com.ject.highfive.recruit.repository.RecruitPostRepository;
import com.ject.highfive.support.ConcertFixture;
import com.ject.highfive.support.MySqlRepositoryTest;
import com.ject.highfive.support.RecruitPostFixture;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.jpa.test.autoconfigure.TestEntityManager;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.test.context.jdbc.Sql;

// Flyway(V4)를 적용한 MySQL에 ddl-auto=validate로 뜨므로, 통과하면 SQL과 엔티티가 맞는 것이다
// V6의 공연 주최 밴드 FK 때문에 주최 밴드 3을 SQL로 넣는다 (JECT-253). 채팅을 실제 밴드로 바꿀 때 지운다
@MySqlRepositoryTest
@Sql("/sql/chat-host-band.sql")
class ChatRoomRepositoryTest {

  private static final Long INQUIRER_BAND_ID = 2L;

  @Autowired ChatRoomRepository chatRoomRepository;
  @Autowired ChatMessageRepository chatMessageRepository;
  @Autowired ConcertRepository concertRepository;
  @Autowired RecruitPostRepository recruitPostRepository;
  @Autowired TestEntityManager em;

  private RecruitPost savedPost() {
    Concert concert = concertRepository.saveAndFlush(ConcertFixture.concert());
    return recruitPostRepository.saveAndFlush(RecruitPostFixture.recruitPost(concert));
  }

  private ChatRoom inquiry(RecruitPost post, Long inquirerBandId) {
    return ChatRoom.inquiry(
        post.getId(), post.getConcert().getId(), ConcertFixture.HOST_BAND_ID, inquirerBandId);
  }

  @Test
  @DisplayName("공고와 문의 밴드로 기존 문의방을 찾는다")
  void findByRecruitPostIdAndInquirerBandId() {
    RecruitPost post = savedPost();
    ChatRoom saved = chatRoomRepository.saveAndFlush(inquiry(post, INQUIRER_BAND_ID));
    em.clear();

    assertThat(
            chatRoomRepository.findByRecruitPostIdAndInquirerBandId(post.getId(), INQUIRER_BAND_ID))
        .get()
        .extracting(ChatRoom::getId)
        .isEqualTo(saved.getId());
    assertThat(chatRoomRepository.findByRecruitPostIdAndInquirerBandId(post.getId(), 99L))
        .isEmpty();
  }

  @Test
  @DisplayName("같은 공고에 같은 밴드의 문의방은 하나뿐이다")
  void uniquePostInquirer() {
    RecruitPost post = savedPost();
    chatRoomRepository.saveAndFlush(inquiry(post, INQUIRER_BAND_ID));

    assertThatThrownBy(() -> chatRoomRepository.saveAndFlush(inquiry(post, INQUIRER_BAND_ID)))
        .isInstanceOf(DataIntegrityViolationException.class);
  }

  @Test
  @DisplayName("다른 밴드는 같은 공고에 각자 문의방을 만들 수 있다")
  void otherBandSamePost() {
    RecruitPost post = savedPost();
    chatRoomRepository.saveAndFlush(inquiry(post, INQUIRER_BAND_ID));
    chatRoomRepository.saveAndFlush(inquiry(post, 4L));

    assertThat(chatRoomRepository.count()).isEqualTo(2);
  }

  @Test
  @DisplayName("메시지를 저장하면 생성 시각이 채워지고 방의 마지막 메시지로 기록된다")
  void saveMessagesAndUpdateLast() {
    ChatRoom room = chatRoomRepository.saveAndFlush(inquiry(savedPost(), INQUIRER_BAND_ID));
    ChatMessage text =
        chatMessageRepository.saveAndFlush(ChatMessage.text(room, 2L, INQUIRER_BAND_ID, "안녕하세요"));
    ChatMessage system =
        chatMessageRepository.saveAndFlush(ChatMessage.system(room, SystemMessageType.ACCEPTED));
    chatRoomRepository.updateLastMessage(room.getId(), system.getId(), system.getCreatedAt());
    em.clear();

    ChatRoom found = chatRoomRepository.findById(room.getId()).orElseThrow();
    ChatMessage foundText = chatMessageRepository.findById(text.getId()).orElseThrow();
    ChatMessage foundSystem = chatMessageRepository.findById(system.getId()).orElseThrow();

    assertThat(foundText.getType()).isEqualTo(ChatMessageType.TEXT);
    assertThat(foundText.getCreatedAt()).isNotNull();
    assertThat(foundSystem.getType()).isEqualTo(ChatMessageType.SYSTEM);
    assertThat(foundSystem.getSenderUserId()).isNull();
    assertThat(found.getLastMessageId()).isEqualTo(system.getId());
    assertThat(found.getLastMessageAt()).isNotNull();
  }

  @Test
  @DisplayName("이전 메시지로는 마지막 메시지를 덮어쓰지 않고, 버전도 올리지 않는다")
  void updateLastMessageKeepsNewest() {
    ChatRoom room = chatRoomRepository.saveAndFlush(inquiry(savedPost(), INQUIRER_BAND_ID));
    final Long version = room.getVersion();
    ChatMessage older =
        chatMessageRepository.saveAndFlush(ChatMessage.text(room, 2L, INQUIRER_BAND_ID, "첫 번째"));
    ChatMessage newer =
        chatMessageRepository.saveAndFlush(ChatMessage.text(room, 2L, INQUIRER_BAND_ID, "두 번째"));

    chatRoomRepository.updateLastMessage(room.getId(), newer.getId(), newer.getCreatedAt());
    int updated =
        chatRoomRepository.updateLastMessage(room.getId(), older.getId(), older.getCreatedAt());
    em.clear();

    ChatRoom found = chatRoomRepository.findById(room.getId()).orElseThrow();
    assertThat(updated).isZero();
    assertThat(found.getLastMessageId()).isEqualTo(newer.getId());
    assertThat(found.getVersion()).isEqualTo(version);
  }
}
