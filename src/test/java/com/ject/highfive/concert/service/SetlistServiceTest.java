package com.ject.highfive.concert.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import com.ject.highfive.band.entity.Band;
import com.ject.highfive.band.entity.BandStatus;
import com.ject.highfive.band.repository.BandGenreRepository;
import com.ject.highfive.band.repository.BandRepository;
import com.ject.highfive.band.service.BandMemberCounter;
import com.ject.highfive.concert.dto.SetlistResponse;
import com.ject.highfive.concert.dto.SetlistSaveRequest;
import com.ject.highfive.concert.dto.SetlistSongRequest;
import com.ject.highfive.concert.entity.Concert;
import com.ject.highfive.concert.entity.ConcertTeam;
import com.ject.highfive.concert.entity.ConcertTeamStatus;
import com.ject.highfive.concert.entity.SetlistItem;
import com.ject.highfive.concert.entity.SetlistSongType;
import com.ject.highfive.concert.exception.ConcertErrorCode;
import com.ject.highfive.concert.repository.ConcertRepository;
import com.ject.highfive.concert.repository.ConcertTeamRepository;
import com.ject.highfive.concert.repository.SetlistItemRepository;
import com.ject.highfive.global.exception.AuthErrorCode;
import com.ject.highfive.global.exception.BusinessException;
import com.ject.highfive.support.BandFixture;
import com.ject.highfive.support.ConcertFixture;
import com.ject.highfive.support.TestClock;
import java.time.Clock;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

@ExtendWith(MockitoExtension.class)
class SetlistServiceTest {

  private static final Long CONCERT_ID = 10L;
  private static final Long BAND_ID = 3L;
  private static final Long USER_ID = 7L;
  private static final Long TEAM_ID = 100L;

  @Mock ConcertRepository concertRepository;
  @Mock ConcertTeamRepository concertTeamRepository;
  @Mock ConcertPermissionChecker concertPermissionChecker;
  @Mock BandRepository bandRepository;
  @Mock BandGenreRepository bandGenreRepository;
  @Mock BandMemberCounter bandMemberCounter;
  @Mock SetlistItemRepository setlistItemRepository;
  @Spy Clock clock = TestClock.fixed();
  @InjectMocks SetlistService setlistService;

  private Concert concert;
  private ConcertTeam team;
  private Band band;

  @BeforeEach
  void setUp() {
    concert = ConcertFixture.concert(BAND_ID);
    team = ConcertTeam.builder().concert(concert).bandId(BAND_ID).build();
    ReflectionTestUtils.setField(team, "id", TEAM_ID);
    band = BandFixture.band();
    ReflectionTestUtils.setField(band, "id", BAND_ID);
  }

  private void givenConcertAndTeam() {
    given(concertRepository.findWithoutLockByIdAndDeletedAtIsNull(CONCERT_ID))
        .willReturn(Optional.of(concert));
    given(
            concertTeamRepository.findByConcertIdAndBandIdAndStatus(
                CONCERT_ID, BAND_ID, ConcertTeamStatus.JOINED))
        .willReturn(Optional.of(team));
  }

  private void givenBandAndMembers() {
    given(bandRepository.findAllByIdInAndStatus(List.of(BAND_ID), BandStatus.ACTIVE))
        .willReturn(List.of(band));
    given(bandGenreRepository.findAllByBandIdInOrderByIdAsc(List.of(BAND_ID)))
        .willReturn(List.of());
    given(bandMemberCounter.countActiveMembers(Set.of(BAND_ID))).willReturn(Map.of(BAND_ID, 4));
  }

  private static SetlistItem searched(int order) {
    return SetlistItem.builder()
        .concertTeamId(TEAM_ID)
        .songType(SetlistSongType.SEARCHED)
        .songTitle("Wonderwall")
        .artist("Oasis")
        .trackId("abc123")
        .durationSeconds(258)
        .albumImageUrl("https://img/1")
        .playOrder(order)
        .build();
  }

  private static SetlistItem original(int order) {
    return SetlistItem.builder()
        .concertTeamId(TEAM_ID)
        .songType(SetlistSongType.ORIGINAL)
        .songTitle("새벽의 노래")
        .playOrder(order)
        .build();
  }

  private void assertErrorCode(Runnable call, Object expected) {
    assertThatThrownBy(call::run)
        .isInstanceOfSatisfying(
            BusinessException.class, e -> assertThat(e.getErrorCode()).isEqualTo(expected));
  }

  @Test
  @DisplayName("곡을 순서대로 주고, SEARCHED에만 Spotify 링크를 만들어 준다")
  void getReturnsSongs() {
    givenConcertAndTeam();
    givenBandAndMembers();
    given(concertPermissionChecker.checkParticipant(CONCERT_ID, USER_ID))
        .willReturn(Set.of(BAND_ID));
    given(setlistItemRepository.findByConcertTeamIdOrderByPlayOrderAsc(TEAM_ID))
        .willReturn(List.of(original(1), searched(2)));

    SetlistResponse response = setlistService.get(CONCERT_ID, BAND_ID, USER_ID);

    assertThat(response.songs()).hasSize(2);
    assertThat(response.songs().get(0).type()).isEqualTo(SetlistSongType.ORIGINAL);
    assertThat(response.songs().get(0).artist()).isNull();
    assertThat(response.songs().get(0).externalUrl()).isNull();
    assertThat(response.songs().get(1).externalUrl())
        .isEqualTo("https://open.spotify.com/track/abc123");
    assertThat(response.band().memberCount()).isEqualTo(4);
  }

  @Test
  @DisplayName("곡이 없으면 songs는 빈 배열이다")
  void getEmpty() {
    givenConcertAndTeam();
    givenBandAndMembers();
    given(concertPermissionChecker.checkParticipant(CONCERT_ID, USER_ID))
        .willReturn(Set.of(BAND_ID));
    given(setlistItemRepository.findByConcertTeamIdOrderByPlayOrderAsc(TEAM_ID))
        .willReturn(List.of());

    assertThat(setlistService.get(CONCERT_ID, BAND_ID, USER_ID).songs()).isEmpty();
  }

  @Test
  @DisplayName("내 참여 밴드의 셋리스트면 canEdit이 true이고, 주최 밴드면 isHost가 true다")
  void getCanEditAndIsHost() {
    givenConcertAndTeam();
    givenBandAndMembers();
    given(setlistItemRepository.findByConcertTeamIdOrderByPlayOrderAsc(TEAM_ID))
        .willReturn(List.of());
    given(concertPermissionChecker.checkParticipant(CONCERT_ID, USER_ID))
        .willReturn(Set.of(BAND_ID, 99L));

    SetlistResponse response = setlistService.get(CONCERT_ID, BAND_ID, USER_ID);

    assertThat(response.canEdit()).isTrue();
    assertThat(response.isHost()).isTrue();
  }

  @Test
  @DisplayName("끝난 공연이면 내 밴드의 셋리스트도 canEdit이 false이고 곡은 그대로 보여 준다")
  void getEndedConcertIsReadOnly() {
    ReflectionTestUtils.setField(concert, "performDate", TestClock.TODAY.minusDays(1));
    givenConcertAndTeam();
    givenBandAndMembers();
    given(concertPermissionChecker.checkParticipant(CONCERT_ID, USER_ID))
        .willReturn(Set.of(BAND_ID));
    given(setlistItemRepository.findByConcertTeamIdOrderByPlayOrderAsc(TEAM_ID))
        .willReturn(List.of(original(1)));

    SetlistResponse response = setlistService.get(CONCERT_ID, BAND_ID, USER_ID);

    assertThat(response.canEdit()).isFalse();
    assertThat(response.songs()).hasSize(1);
  }

  @Test
  @DisplayName("공연 당일은 끝나지 않은 공연이라 canEdit이 true다")
  void getOnPerformDayIsEditable() {
    ReflectionTestUtils.setField(concert, "performDate", TestClock.TODAY);
    givenConcertAndTeam();
    givenBandAndMembers();
    given(concertPermissionChecker.checkParticipant(CONCERT_ID, USER_ID))
        .willReturn(Set.of(BAND_ID));
    given(setlistItemRepository.findByConcertTeamIdOrderByPlayOrderAsc(TEAM_ID))
        .willReturn(List.of());

    assertThat(setlistService.get(CONCERT_ID, BAND_ID, USER_ID).canEdit()).isTrue();
  }

  @Test
  @DisplayName("다른 팀 셋리스트는 열람만 되어 canEdit이 false이고 주최 팀이 아니면 isHost도 false다")
  void getOtherTeamIsReadOnly() {
    Long guestBandId = 4L;
    ConcertTeam guestTeam = ConcertTeam.builder().concert(concert).bandId(guestBandId).build();
    ReflectionTestUtils.setField(guestTeam, "id", 101L);
    Band guest = BandFixture.band();
    ReflectionTestUtils.setField(guest, "id", guestBandId);
    given(concertRepository.findWithoutLockByIdAndDeletedAtIsNull(CONCERT_ID))
        .willReturn(Optional.of(concert));
    given(
            concertTeamRepository.findByConcertIdAndBandIdAndStatus(
                CONCERT_ID, guestBandId, ConcertTeamStatus.JOINED))
        .willReturn(Optional.of(guestTeam));
    given(bandRepository.findAllByIdInAndStatus(List.of(guestBandId), BandStatus.ACTIVE))
        .willReturn(List.of(guest));
    given(bandGenreRepository.findAllByBandIdInOrderByIdAsc(List.of(guestBandId)))
        .willReturn(List.of());
    given(bandMemberCounter.countActiveMembers(Set.of(guestBandId))).willReturn(Map.of());
    given(setlistItemRepository.findByConcertTeamIdOrderByPlayOrderAsc(101L)).willReturn(List.of());
    given(concertPermissionChecker.checkParticipant(CONCERT_ID, USER_ID))
        .willReturn(Set.of(BAND_ID));

    SetlistResponse response = setlistService.get(CONCERT_ID, guestBandId, USER_ID);

    assertThat(response.canEdit()).isFalse();
    assertThat(response.isHost()).isFalse();
    assertThat(response.band().memberCount()).isZero();
  }

  @Test
  @DisplayName("공연이 없으면 404 CONCERT_001이다")
  void getConcertNotFound() {
    given(concertRepository.findWithoutLockByIdAndDeletedAtIsNull(CONCERT_ID))
        .willReturn(Optional.empty());

    assertErrorCode(
        () -> setlistService.get(CONCERT_ID, BAND_ID, USER_ID), ConcertErrorCode.CONCERT_NOT_FOUND);
  }

  @Test
  @DisplayName("참여 팀 멤버가 아니면 403이고 곡을 읽지 않는다")
  void getForbidden() {
    given(concertRepository.findWithoutLockByIdAndDeletedAtIsNull(CONCERT_ID))
        .willReturn(Optional.of(concert));
    given(concertPermissionChecker.checkParticipant(CONCERT_ID, USER_ID))
        .willThrow(new BusinessException(AuthErrorCode.FORBIDDEN));

    assertErrorCode(
        () -> setlistService.get(CONCERT_ID, BAND_ID, USER_ID), AuthErrorCode.FORBIDDEN);
    verify(setlistItemRepository, never()).findByConcertTeamIdOrderByPlayOrderAsc(any());
  }

  @Test
  @DisplayName("이 공연에 참여 중이 아닌 밴드면 404 CONCERT_007이다")
  void getTeamNotParticipating() {
    given(concertRepository.findWithoutLockByIdAndDeletedAtIsNull(CONCERT_ID))
        .willReturn(Optional.of(concert));
    given(concertPermissionChecker.checkParticipant(CONCERT_ID, USER_ID))
        .willReturn(Set.of(BAND_ID));
    given(
            concertTeamRepository.findByConcertIdAndBandIdAndStatus(
                CONCERT_ID, 55L, ConcertTeamStatus.JOINED))
        .willReturn(Optional.empty());

    assertErrorCode(
        () -> setlistService.get(CONCERT_ID, 55L, USER_ID),
        ConcertErrorCode.TEAM_NOT_PARTICIPATING);
  }

  @Test
  @DisplayName("삭제된 밴드의 팀이면 404 CONCERT_007이다")
  void getDeletedBand() {
    givenConcertAndTeam();
    given(concertPermissionChecker.checkParticipant(CONCERT_ID, USER_ID))
        .willReturn(Set.of(BAND_ID));
    given(bandRepository.findAllByIdInAndStatus(List.of(BAND_ID), BandStatus.ACTIVE))
        .willReturn(List.of());

    assertErrorCode(
        () -> setlistService.get(CONCERT_ID, BAND_ID, USER_ID),
        ConcertErrorCode.TEAM_NOT_PARTICIPATING);
  }

  private static SetlistSaveRequest saveRequest() {
    return new SetlistSaveRequest(
        List.of(
            new SetlistSongRequest(SetlistSongType.ORIGINAL, "새벽의 노래", null, null, 252, null),
            new SetlistSongRequest(
                SetlistSongType.SEARCHED, "Wonderwall", "abc123", "Oasis", 258, "https://img/1")));
  }

  private void givenLockedTeam() {
    given(concertRepository.findWithoutLockByIdAndDeletedAtIsNull(CONCERT_ID))
        .willReturn(Optional.of(concert));
    given(concertTeamRepository.findForUpdateJoined(CONCERT_ID, BAND_ID))
        .willReturn(Optional.of(team));
  }

  @Test
  @DisplayName("저장은 기존 곡을 지우고 보낸 순서대로 1부터 번호를 매겨 넣는다")
  @SuppressWarnings("unchecked")
  void replaceSavesInOrder() {
    givenLockedTeam();
    given(concertPermissionChecker.participantBandIds(CONCERT_ID, USER_ID))
        .willReturn(Set.of(BAND_ID));

    setlistService.replace(CONCERT_ID, BAND_ID, USER_ID, saveRequest());

    ArgumentCaptor<List<SetlistItem>> saved = ArgumentCaptor.forClass(List.class);
    InOrder inOrder = inOrder(setlistItemRepository);
    inOrder.verify(setlistItemRepository).deleteAllByTeamId(TEAM_ID);
    inOrder.verify(setlistItemRepository).saveAll(saved.capture());
    assertThat(saved.getValue())
        .extracting(SetlistItem::getPlayOrder, SetlistItem::getSongTitle, SetlistItem::getSongType)
        .containsExactly(
            tuple(1, "새벽의 노래", SetlistSongType.ORIGINAL),
            tuple(2, "Wonderwall", SetlistSongType.SEARCHED));
    assertThat(saved.getValue()).allMatch(item -> TEAM_ID.equals(item.getConcertTeamId()));
  }

  @Test
  @DisplayName("빈 배열이면 기존 곡을 모두 지우고 새로 넣는 곡은 없다")
  @SuppressWarnings("unchecked")
  void replacesWithEmptyList() {
    givenLockedTeam();
    given(concertPermissionChecker.participantBandIds(CONCERT_ID, USER_ID))
        .willReturn(Set.of(BAND_ID));

    setlistService.replace(CONCERT_ID, BAND_ID, USER_ID, new SetlistSaveRequest(List.of()));

    verify(setlistItemRepository).deleteAllByTeamId(TEAM_ID);
    ArgumentCaptor<List<SetlistItem>> saved = ArgumentCaptor.forClass(List.class);
    verify(setlistItemRepository).saveAll(saved.capture());
    assertThat(saved.getValue()).isEmpty();
  }

  @Test
  @DisplayName("그 밴드의 멤버가 아니면 403이고 기존 곡을 지우지 않는다")
  void forbiddenKeepsExisting() {
    givenLockedTeam();
    given(concertPermissionChecker.participantBandIds(CONCERT_ID, USER_ID)).willReturn(Set.of(99L));

    assertErrorCode(
        () -> setlistService.replace(CONCERT_ID, BAND_ID, USER_ID, saveRequest()),
        AuthErrorCode.FORBIDDEN);
    verify(setlistItemRepository, never()).deleteAllByTeamId(any());
    verify(setlistItemRepository, never()).saveAll(any());
  }

  @Test
  @DisplayName("참여 중이 아닌 밴드면 404 CONCERT_007이다")
  void replaceTeamNotParticipating() {
    given(concertRepository.findWithoutLockByIdAndDeletedAtIsNull(CONCERT_ID))
        .willReturn(Optional.of(concert));
    given(concertTeamRepository.findForUpdateJoined(CONCERT_ID, BAND_ID))
        .willReturn(Optional.empty());

    assertErrorCode(
        () -> setlistService.replace(CONCERT_ID, BAND_ID, USER_ID, saveRequest()),
        ConcertErrorCode.TEAM_NOT_PARTICIPATING);
  }

  @Test
  @DisplayName("끝난 공연이면 409 CONCERT_016이고 기존 곡을 지우지 않는다")
  void replaceEndedConcertRejected() {
    ReflectionTestUtils.setField(concert, "performDate", TestClock.TODAY.minusDays(1));
    givenLockedTeam();
    given(concertPermissionChecker.participantBandIds(CONCERT_ID, USER_ID))
        .willReturn(Set.of(BAND_ID));

    assertErrorCode(
        () -> setlistService.replace(CONCERT_ID, BAND_ID, USER_ID, saveRequest()),
        ConcertErrorCode.SETLIST_CONCERT_ENDED);
    verify(setlistItemRepository, never()).deleteAllByTeamId(any());
    verify(setlistItemRepository, never()).saveAll(any());
  }

  @Test
  @DisplayName("공연 당일에는 저장된다. 끝난 공연의 기준은 다음 날 0시부터다")
  void replaceOnPerformDayAllowed() {
    ReflectionTestUtils.setField(concert, "performDate", TestClock.TODAY);
    givenLockedTeam();
    given(concertPermissionChecker.participantBandIds(CONCERT_ID, USER_ID))
        .willReturn(Set.of(BAND_ID));

    setlistService.replace(CONCERT_ID, BAND_ID, USER_ID, saveRequest());

    verify(setlistItemRepository).deleteAllByTeamId(TEAM_ID);
  }

  @Test
  @DisplayName("날짜가 미정인 공연은 끝나지 않은 것이라 저장된다")
  void replaceUndatedConcertAllowed() {
    ReflectionTestUtils.setField(concert, "performDate", null);
    givenLockedTeam();
    given(concertPermissionChecker.participantBandIds(CONCERT_ID, USER_ID))
        .willReturn(Set.of(BAND_ID));

    setlistService.replace(CONCERT_ID, BAND_ID, USER_ID, saveRequest());

    verify(setlistItemRepository).deleteAllByTeamId(TEAM_ID);
  }

  @Test
  @DisplayName("멤버가 아닌 사람에게는 끝난 공연이어도 409가 아니라 403을 준다")
  void replaceEndedConcertNonMemberGets403() {
    ReflectionTestUtils.setField(concert, "performDate", TestClock.TODAY.minusDays(1));
    givenLockedTeam();
    given(concertPermissionChecker.participantBandIds(CONCERT_ID, USER_ID)).willReturn(Set.of(99L));

    assertErrorCode(
        () -> setlistService.replace(CONCERT_ID, BAND_ID, USER_ID, saveRequest()),
        AuthErrorCode.FORBIDDEN);
  }

  @Test
  @DisplayName("공연이 없으면 404 CONCERT_001이고 팀 락을 잡지 않는다")
  void replaceConcertNotFound() {
    given(concertRepository.findWithoutLockByIdAndDeletedAtIsNull(CONCERT_ID))
        .willReturn(Optional.empty());

    assertErrorCode(
        () -> setlistService.replace(CONCERT_ID, BAND_ID, USER_ID, saveRequest()),
        ConcertErrorCode.CONCERT_NOT_FOUND);
    verify(concertTeamRepository, never()).findForUpdateJoined(any(), any());
  }
}
