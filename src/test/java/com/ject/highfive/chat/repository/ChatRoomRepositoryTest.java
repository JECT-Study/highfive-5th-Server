package com.ject.highfive.chat.repository;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.ject.highfive.band.repository.BandRepository;
import com.ject.highfive.chat.entity.ChatMessage;
import com.ject.highfive.chat.entity.ChatMessageType;
import com.ject.highfive.chat.entity.ChatRoom;
import com.ject.highfive.chat.entity.SystemMessageType;
import com.ject.highfive.concert.entity.Concert;
import com.ject.highfive.concert.repository.ConcertRepository;
import com.ject.highfive.recruit.entity.RecruitPost;
import com.ject.highfive.recruit.repository.RecruitPostRepository;
import com.ject.highfive.support.BandFixture;
import com.ject.highfive.support.ConcertFixture;
import com.ject.highfive.support.MySqlRepositoryTest;
import com.ject.highfive.support.RecruitPostFixture;
import java.time.LocalDateTime;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.jpa.test.autoconfigure.TestEntityManager;
import org.springframework.dao.DataIntegrityViolationException;

// Flyway(V4·V7)를 적용한 MySQL에 ddl-auto=validate로 뜨므로, 통과하면 SQL과 엔티티가 맞는 것이다.
// V6·V7 FK 때문에 공연의 주최 밴드와 채팅방의 두 밴드를 실제로 저장한다
@MySqlRepositoryTest
class ChatRoomRepositoryTest {

  // 메시지 작성자. chat_messages.sender_user_id에는 FK가 없어 회원을 저장하지 않는다
  private static final Long SENDER_USER_ID = 1L;

  @Autowired ChatRoomRepository chatRoomRepository;
  @Autowired ChatMessageRepository chatMessageRepository;
  @Autowired ConcertRepository concertRepository;
  @Autowired RecruitPostRepository recruitPostRepository;
  @Autowired BandRepository bandRepository;
  @Autowired TestEntityManager em;

  private Long hostBandId;
  private Long inquirerBandId;

  @BeforeEach
  void setUp() {
    hostBandId = savedBandId();
    inquirerBandId = savedBandId();
  }

  private Long savedBandId() {
    return bandRepository.saveAndFlush(BandFixture.band()).getId();
  }

  private RecruitPost savedPost() {
    Concert concert = concertRepository.saveAndFlush(ConcertFixture.concert(hostBandId));
    return recruitPostRepository.saveAndFlush(RecruitPostFixture.recruitPost(concert));
  }

  private ChatRoom inquiry(RecruitPost post, Long inquirerBandId) {
    return ChatRoom.inquiry(post.getId(), post.getConcert().getId(), hostBandId, inquirerBandId);
  }

  @Test
  @DisplayName("공고와 문의 밴드로 열린 문의방을 찾는다")
  void findByOpenRecruitPostIdAndInquirerBandId() {
    RecruitPost post = savedPost();
    ChatRoom saved = chatRoomRepository.saveAndFlush(inquiry(post, inquirerBandId));
    em.clear();

    assertThat(
            chatRoomRepository.findByOpenRecruitPostIdAndInquirerBandId(
                post.getId(), inquirerBandId))
        .get()
        .extracting(ChatRoom::getId)
        .isEqualTo(saved.getId());
    // 조회만 하므로 없는 밴드 id여도 된다 (FK는 저장할 때만 본다)
    assertThat(
            chatRoomRepository.findByOpenRecruitPostIdAndInquirerBandId(
                post.getId(), Long.MAX_VALUE))
        .isEmpty();
  }

  @Test
  @DisplayName("같은 공고에 같은 밴드의 문의방은 하나뿐이다")
  void uniquePostInquirer() {
    RecruitPost post = savedPost();
    chatRoomRepository.saveAndFlush(inquiry(post, inquirerBandId));

    assertThatThrownBy(() -> chatRoomRepository.saveAndFlush(inquiry(post, inquirerBandId)))
        .isInstanceOf(DataIntegrityViolationException.class);
  }

  @Test
  @DisplayName("다른 밴드는 같은 공고에 각자 문의방을 만들 수 있다")
  void otherBandSamePost() {
    RecruitPost post = savedPost();
    Long otherBandId = savedBandId();
    chatRoomRepository.saveAndFlush(inquiry(post, inquirerBandId));
    chatRoomRepository.saveAndFlush(inquiry(post, otherBandId));

    assertThat(chatRoomRepository.count()).isEqualTo(2);
  }

  @Test
  @DisplayName("없는 밴드로는 채팅방을 저장할 수 없다 (V7 FK)")
  void bandForeignKey() {
    RecruitPost post = savedPost();

    assertThatThrownBy(() -> chatRoomRepository.saveAndFlush(inquiry(post, Long.MAX_VALUE)))
        .isInstanceOf(DataIntegrityViolationException.class);
  }

  @Test
  @DisplayName("메시지를 저장하면 생성 시각이 채워지고 방의 마지막 메시지로 기록된다")
  void saveMessagesAndUpdateLast() {
    ChatRoom room = chatRoomRepository.saveAndFlush(inquiry(savedPost(), inquirerBandId));
    ChatMessage text =
        chatMessageRepository.saveAndFlush(
            ChatMessage.text(room, SENDER_USER_ID, inquirerBandId, "안녕하세요"));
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
    ChatRoom room = chatRoomRepository.saveAndFlush(inquiry(savedPost(), inquirerBandId));
    final Long version = room.getVersion();
    ChatMessage older =
        chatMessageRepository.saveAndFlush(
            ChatMessage.text(room, SENDER_USER_ID, inquirerBandId, "첫 번째"));
    ChatMessage newer =
        chatMessageRepository.saveAndFlush(
            ChatMessage.text(room, SENDER_USER_ID, inquirerBandId, "두 번째"));

    chatRoomRepository.updateLastMessage(room.getId(), newer.getId(), newer.getCreatedAt());
    int updated =
        chatRoomRepository.updateLastMessage(room.getId(), older.getId(), older.getCreatedAt());
    em.clear();

    ChatRoom found = chatRoomRepository.findById(room.getId()).orElseThrow();
    assertThat(updated).isZero();
    assertThat(found.getLastMessageId()).isEqualTo(newer.getId());
    assertThat(found.getVersion()).isEqualTo(version);
  }

  @Test
  @DisplayName("같은 밴드 프로필에 같은 밴드의 문의방은 하나뿐이다")
  void uniqueProfileInquirer() {
    chatRoomRepository.saveAndFlush(ChatRoom.bandInquiry(hostBandId, inquirerBandId));

    assertThatThrownBy(
            () -> chatRoomRepository.saveAndFlush(ChatRoom.bandInquiry(hostBandId, inquirerBandId)))
        .isInstanceOf(DataIntegrityViolationException.class);
  }

  @Test
  @DisplayName("프로필 문의는 방향마다 따로이고, 같은 두 밴드의 공고 문의와도 따로다")
  void profileInquiryCoexists() {
    chatRoomRepository.saveAndFlush(ChatRoom.bandInquiry(hostBandId, inquirerBandId));
    // 반대 방향 프로필 문의
    chatRoomRepository.saveAndFlush(ChatRoom.bandInquiry(inquirerBandId, hostBandId));
    // 같은 두 밴드의 공고 문의
    chatRoomRepository.saveAndFlush(inquiry(savedPost(), inquirerBandId));

    assertThat(chatRoomRepository.count()).isEqualTo(3);
  }

  @Test
  @DisplayName("프로필 주인 밴드와 문의 밴드로 기존 프로필 문의방을 찾는다")
  void findByProfileTargetBandIdAndInquirerBandId() {
    ChatRoom saved =
        chatRoomRepository.saveAndFlush(ChatRoom.bandInquiry(hostBandId, inquirerBandId));
    // 공고 문의방은 찾지 않는다
    chatRoomRepository.saveAndFlush(inquiry(savedPost(), inquirerBandId));
    em.clear();

    assertThat(
            chatRoomRepository.findByProfileTargetBandIdAndInquirerBandId(
                hostBandId, inquirerBandId))
        .get()
        .extracting(ChatRoom::getId)
        .isEqualTo(saved.getId());
    assertThat(
            chatRoomRepository.findByProfileTargetBandIdAndInquirerBandId(
                inquirerBandId, hostBandId))
        .isEmpty();
  }

  @Test
  @DisplayName("공연 채팅방은 두 밴드 없이 저장되고, 공연마다 하나뿐이다")
  void concertRoomUniquePerConcert() {
    Concert concert = concertRepository.saveAndFlush(ConcertFixture.concert(hostBandId));
    ChatRoom saved = chatRoomRepository.saveAndFlush(ChatRoom.concertRoom(concert.getId()));
    em.clear();

    assertThat(chatRoomRepository.findByConcertRoomConcertId(concert.getId()))
        .get()
        .extracting(ChatRoom::getId)
        .isEqualTo(saved.getId());
    assertThatThrownBy(() -> chatRoomRepository.saveAndFlush(ChatRoom.concertRoom(concert.getId())))
        .isInstanceOf(DataIntegrityViolationException.class);
  }

  @Test
  @DisplayName("공연 채팅방과 같은 공연의 공고 문의방은 함께 있을 수 있다")
  void concertRoomCoexistsWithPostInquiry() {
    RecruitPost post = savedPost();
    chatRoomRepository.saveAndFlush(inquiry(post, inquirerBandId));
    chatRoomRepository.saveAndFlush(ChatRoom.concertRoom(post.getConcert().getId()));

    assertThat(chatRoomRepository.count()).isEqualTo(2);
  }

  @Test
  @DisplayName("대표자 변경 안내 메시지를 저장하고 대상 밴드·회원을 읽는다 (V17)")
  void saveLeaderChangedMessage() {
    ChatRoom room = chatRoomRepository.saveAndFlush(inquiry(savedPost(), inquirerBandId));
    ChatMessage saved =
        chatMessageRepository.saveAndFlush(
            ChatMessage.leaderChanged(room, inquirerBandId, SENDER_USER_ID));
    em.clear();

    ChatMessage found = chatMessageRepository.findById(saved.getId()).orElseThrow();
    assertThat(found.getSystemType()).isEqualTo(SystemMessageType.LEADER_CHANGED);
    assertThat(found.getSubjectBandId()).isEqualTo(inquirerBandId);
    assertThat(found.getSubjectUserId()).isEqualTo(SENDER_USER_ID);
  }

  @Test
  @DisplayName("한쪽이 나간 문의방은 찾지 않고, 같은 공고·프로필에 새 문의방을 만들 수 있다 (V43)")
  void closedRoomAllowsNewRoom() {
    RecruitPost post = savedPost();
    ChatRoom postRoom = chatRoomRepository.saveAndFlush(inquiry(post, inquirerBandId));
    ChatRoom profileRoom =
        chatRoomRepository.saveAndFlush(ChatRoom.bandInquiry(hostBandId, inquirerBandId));

    chatRoomRepository.markInquirerLeft(postRoom.getId(), LocalDateTime.now());
    chatRoomRepository.markTargetLeft(profileRoom.getId(), LocalDateTime.now());
    em.clear();

    assertThat(
            chatRoomRepository.findByOpenRecruitPostIdAndInquirerBandId(
                post.getId(), inquirerBandId))
        .isEmpty();
    assertThat(
            chatRoomRepository.findByProfileTargetBandIdAndInquirerBandId(
                hostBandId, inquirerBandId))
        .isEmpty();
    chatRoomRepository.saveAndFlush(inquiry(post, inquirerBandId));
    chatRoomRepository.saveAndFlush(ChatRoom.bandInquiry(hostBandId, inquirerBandId));
    assertThat(chatRoomRepository.count()).isEqualTo(4);
  }
}
