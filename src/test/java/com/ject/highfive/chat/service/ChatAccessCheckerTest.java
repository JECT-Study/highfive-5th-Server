package com.ject.highfive.chat.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;

import com.ject.highfive.chat.entity.ChatRoom;
import com.ject.highfive.chat.exception.ChatErrorCode;
import com.ject.highfive.chat.repository.ChatRoomUserStateRepository;
import com.ject.highfive.global.exception.AuthErrorCode;
import com.ject.highfive.global.exception.BusinessException;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class ChatAccessCheckerTest {

  private static final Long TARGET_BAND = 1L;
  private static final Long INQUIRER_BAND = 2L;
  private static final Long OTHER_BAND = 3L;

  private final FakeChatBandReader reader = new FakeChatBandReader();
  private final FakeParticipants participants = new FakeParticipants();
  // 나가기 기록은 ChatApiTest에서 실제 DB로 확인한다. 여기서는 늘 나가지 않은 상태
  private final ChatAccessChecker checker =
      new ChatAccessChecker(reader, participants, mock(ChatRoomUserStateRepository.class));
  private final ChatRoom room = ChatRoom.inquiry(100L, 200L, TARGET_BAND, INQUIRER_BAND);

  @Test
  @DisplayName("문의방은 양쪽 대표자만 볼 수 있다. 팀원과 다른 밴드는 FORBIDDEN (#19)")
  void checkReadable() {
    reader.leader(10L, INQUIRER_BAND);
    reader.member(11L, OTHER_BAND);
    reader.member(12L, INQUIRER_BAND);

    assertThatCode(() -> checker.checkReadable(room, 10L)).doesNotThrowAnyException();
    assertForbidden(() -> checker.checkReadable(room, 11L));
    assertForbidden(() -> checker.checkReadable(room, 12L));
  }

  @Test
  @DisplayName("멤버지만 대표자가 아니면 보낼 수 없다")
  void memberCannotWrite() {
    reader.member(10L, INQUIRER_BAND);

    assertForbidden(() -> checker.resolveSenderBands(room, 10L));
  }

  @Test
  @DisplayName("한쪽 밴드의 대표자면 그 밴드로 보낸다")
  void oneLeaderBand() {
    reader.leader(10L, INQUIRER_BAND);

    assertThat(checker.resolveSenderBands(room, 10L)).containsExactly(INQUIRER_BAND);
  }

  @Test
  @DisplayName("양쪽 밴드의 대표자면 두 팀 모두로 보낸다 (#30)")
  void bothLeaderBands() {
    reader.leader(10L, TARGET_BAND);
    reader.leader(10L, INQUIRER_BAND);

    assertThat(checker.resolveSenderBands(room, 10L))
        .containsExactlyInAnyOrder(TARGET_BAND, INQUIRER_BAND);
  }

  @Test
  @DisplayName("수락·거절은 공고 밴드의 대표자만 할 수 있다")
  void checkTargetLeader() {
    reader.leader(10L, TARGET_BAND);
    reader.leader(11L, INQUIRER_BAND);

    assertThatCode(() -> checker.checkTargetLeader(room, 10L)).doesNotThrowAnyException();
    assertForbidden(() -> checker.checkTargetLeader(room, 11L));
  }

  private void assertForbidden(org.assertj.core.api.ThrowableAssert.ThrowingCallable call) {
    assertThatThrownBy(call)
        .isInstanceOf(BusinessException.class)
        .extracting("errorCode")
        .isEqualTo(AuthErrorCode.FORBIDDEN);
  }

  // 사용자별 소속 밴드와 대표자 밴드를 직접 정하는 가짜 구현
  private static class FakeChatBandReader implements ChatBandReader {

    private final Map<Long, Set<Long>> members = new HashMap<>();
    private final Map<Long, Set<Long>> leaders = new HashMap<>();

    void member(Long userId, Long bandId) {
      members.computeIfAbsent(userId, id -> new HashSet<>()).add(bandId);
    }

    void leader(Long userId, Long bandId) {
      member(userId, bandId);
      leaders.computeIfAbsent(userId, id -> new HashSet<>()).add(bandId);
    }

    // 권한 확인 테스트에서는 밴드 이름을 쓰지 않는다
    @Override
    public Map<Long, ChatBandSummary> findSummaries(Collection<Long> bandIds) {
      return Map.of();
    }

    @Override
    public Set<Long> findBandIds(Long userId) {
      return members.getOrDefault(userId, Set.of());
    }

    @Override
    public boolean isLeader(Long userId, Long bandId) {
      return leaders.getOrDefault(userId, Set.of()).contains(bandId);
    }

    // 권한 확인 테스트에서는 밴드가 살아 있는지 보지 않는다
    @Override
    public boolean isActiveBand(Long bandId) {
      return true;
    }

    // 권한 확인 테스트에서는 밴드가 살아 있는지 보지 않는다
    @Override
    public Set<Long> findActiveBandIds(Collection<Long> bandIds) {
      return Set.copyOf(bandIds);
    }

    // 권한 확인 테스트에서는 푸시 받는 사람을 보지 않는다
    @Override
    public Set<Long> findLeaderUserIds(Collection<Long> bandIds) {
      return Set.of();
    }

    // 권한 확인 테스트에서는 알림 받는 사람을 보지 않는다
    @Override
    public Set<Long> findMemberUserIds(Collection<Long> bandIds) {
      return Set.of();
    }

    // 권한 확인 테스트에서는 메시지함을 보지 않는다
    @Override
    public Set<Long> findLeaderBandIds(Long userId, Collection<Long> bandIds) {
      return Set.of();
    }
  }

  @Test
  @DisplayName("문의방: 방의 두 밴드 중 내가 대표자인 밴드만 myBandIds로 돌려준다")
  void findMyBandIds() {
    reader.leader(10L, INQUIRER_BAND);
    reader.member(10L, TARGET_BAND);
    reader.member(10L, OTHER_BAND);

    assertThat(checker.findMyBandIds(room, 10L)).containsExactly(INQUIRER_BAND);
  }

  @Test
  @DisplayName("대표자만 입력할 수 있고, 수락 버튼은 PENDING일 때 공고 밴드 대표자에게만 보인다")
  void canWriteAndCanAnswer() {
    reader.leader(10L, TARGET_BAND);
    reader.leader(11L, INQUIRER_BAND);
    reader.member(12L, INQUIRER_BAND);

    assertThat(checker.canWrite(room, 10L)).isTrue();
    assertThat(checker.canWrite(room, 11L)).isTrue();
    assertThat(checker.canWrite(room, 12L)).isFalse();
    assertThat(checker.canAnswer(room, 10L)).isTrue();
    assertThat(checker.canAnswer(room, 11L)).isFalse();

    room.accept();
    assertThat(checker.canAnswer(room, 10L)).isFalse();
  }

  @Test
  @DisplayName("공연 채팅방: 참여 팀 멤버는 보고, 참여 팀 대표자만 보낼 수 있다")
  void concertRoomAccess() {
    participants.joined(300L, TARGET_BAND, INQUIRER_BAND);
    reader.leader(10L, TARGET_BAND);
    reader.member(11L, INQUIRER_BAND);
    reader.leader(12L, OTHER_BAND);
    ChatRoom concertRoom = ChatRoom.concertRoom(300L);

    assertThatCode(() -> checker.checkReadable(concertRoom, 10L)).doesNotThrowAnyException();
    assertThatCode(() -> checker.checkReadable(concertRoom, 11L)).doesNotThrowAnyException();
    assertForbidden(() -> checker.checkReadable(concertRoom, 12L));

    assertThat(checker.resolveSenderBands(concertRoom, 10L)).containsExactly(TARGET_BAND);
    assertThat(checker.canWrite(concertRoom, 11L)).isFalse();
    assertThat(checker.canAnswer(concertRoom, 10L)).isFalse();
  }

  @Test
  @DisplayName("공연 채팅방: 공연에서 빠진 밴드는 더 이상 볼 수 없다")
  void concertRoomAfterLeavingConcert() {
    final ChatRoom concertRoom = ChatRoom.concertRoom(300L);
    reader.leader(10L, INQUIRER_BAND);
    participants.joined(300L, TARGET_BAND, INQUIRER_BAND);
    assertThatCode(() -> checker.checkReadable(concertRoom, 10L)).doesNotThrowAnyException();

    participants.joined(300L, TARGET_BAND);

    assertForbidden(() -> checker.checkReadable(concertRoom, 10L));
  }

  @Test
  @DisplayName("공연 채팅방: 참여 팀 여러 곳의 대표자면 그 팀들 모두로 보낸다")
  void concertRoomMultipleLeaderBands() {
    final ChatRoom concertRoom = ChatRoom.concertRoom(300L);
    participants.joined(300L, TARGET_BAND, INQUIRER_BAND, OTHER_BAND);
    reader.leader(10L, TARGET_BAND);
    reader.leader(10L, OTHER_BAND);

    assertThat(checker.resolveSenderBands(concertRoom, 10L))
        .containsExactlyInAnyOrder(TARGET_BAND, OTHER_BAND);
  }

  @Test
  @DisplayName("공연 채팅방과 밴드 프로필 문의방은 수락·거절 대상이 아니다 (CHAT_008)")
  void notAnswerableRooms() {
    reader.leader(10L, TARGET_BAND);

    assertThatThrownBy(() -> checker.checkTargetLeader(ChatRoom.concertRoom(300L), 10L))
        .isInstanceOf(BusinessException.class)
        .extracting("errorCode")
        .isEqualTo(ChatErrorCode.NOT_ANSWERABLE);
    assertThatThrownBy(
            () -> checker.checkTargetLeader(ChatRoom.bandInquiry(TARGET_BAND, INQUIRER_BAND), 10L))
        .isInstanceOf(BusinessException.class)
        .extracting("errorCode")
        .isEqualTo(ChatErrorCode.NOT_ANSWERABLE);
  }

  // 문의방은 실제처럼 두 밴드를, 공연 채팅방은 테스트가 정한 참여 밴드를 돌려준다
  private static class FakeParticipants extends ChatRoomParticipants {

    private final Map<Long, List<Long>> concertBands = new HashMap<>();

    FakeParticipants() {
      super(null);
    }

    void joined(Long concertId, Long... bandIds) {
      concertBands.put(concertId, List.of(bandIds));
    }

    @Override
    public List<Long> bandIdsOf(ChatRoom room) {
      if (room.isConcertRoom()) {
        return concertBands.getOrDefault(room.getConcertId(), List.of());
      }
      return room.getBandIds();
    }
  }
}
