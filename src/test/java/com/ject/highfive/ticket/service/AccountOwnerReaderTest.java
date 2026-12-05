package com.ject.highfive.ticket.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.given;

import com.ject.highfive.band.entity.BandMember;
import com.ject.highfive.band.entity.BandMemberStatus;
import com.ject.highfive.band.repository.BandMemberRepository;
import com.ject.highfive.band.repository.BandRepository;
import com.ject.highfive.concert.repository.ConcertTeamRepository;
import com.ject.highfive.concert.service.ConcertPermissionChecker;
import com.ject.highfive.support.BandFixture;
import com.ject.highfive.support.TicketPageFixture;
import com.ject.highfive.ticket.entity.TicketPage;
import com.ject.highfive.user.entity.User;
import com.ject.highfive.user.repository.UserPositionRepository;
import com.ject.highfive.user.repository.UserRepository;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

@ExtendWith(MockitoExtension.class)
class AccountOwnerReaderTest {

  private static final Long CONCERT_ID = 12L;
  private static final Long HOST_BAND_ID = 3L;
  // TicketPageFixture는 createdBy(1L)라 처음 계좌 주인은 1번
  private static final Long STORED_OWNER_ID = 1L;
  private static final Long HOST_LEADER_ID = 99L;

  @Mock BandMemberRepository bandMemberRepository;
  @Mock BandRepository bandRepository;
  @Mock ConcertTeamRepository concertTeamRepository;
  @Mock ConcertPermissionChecker concertPermissionChecker;
  @Mock UserRepository userRepository;
  @Mock UserPositionRepository userPositionRepository;
  @InjectMocks AccountOwnerReader reader;

  private final TicketPage page = TicketPageFixture.ticketPage(CONCERT_ID);

  private void givenParticipant(Long userId, boolean participant) {
    given(concertPermissionChecker.participantBandIds(CONCERT_ID, userId))
        .willReturn(participant ? Set.of(HOST_BAND_ID) : Set.of());
  }

  @Test
  @DisplayName("저장된 계좌 주인이 지금 참여 팀 멤버면 그대로 계좌 주인이다")
  void keepsStoredOwnerWhileParticipant() {
    givenParticipant(STORED_OWNER_ID, true);

    assertThat(reader.resolveOwnerUserId(page, HOST_BAND_ID)).isEqualTo(STORED_OWNER_ID);
  }

  @Test
  @DisplayName("저장된 계좌 주인이 참여 팀 멤버가 아니게 되면 주최 대표자로 본다")
  void fallsBackToHostLeader() {
    givenParticipant(STORED_OWNER_ID, false);
    givenHostLeader();

    assertThat(reader.resolveOwnerUserId(page, HOST_BAND_ID)).isEqualTo(HOST_LEADER_ID);
  }

  @Test
  @DisplayName("저장된 계좌 주인이 없으면 주최 대표자로 본다")
  void noStoredOwnerFallsBackToHostLeader() {
    ReflectionTestUtils.setField(page, "accountOwnerUserId", null);
    givenParticipant(null, false);
    givenHostLeader();

    assertThat(reader.resolveOwnerUserId(page, HOST_BAND_ID)).isEqualTo(HOST_LEADER_ID);
  }

  private void givenHostLeader() {
    User leaderUser = User.signUp();
    ReflectionTestUtils.setField(leaderUser, "id", HOST_LEADER_ID);
    BandMember leader =
        BandMember.leader(BandFixture.band(), leaderUser, LocalDateTime.of(2026, 1, 1, 0, 0));
    given(bandMemberRepository.findMembersWithUser(HOST_BAND_ID, BandMemberStatus.ACTIVE))
        .willReturn(List.of(leader));
  }
}
