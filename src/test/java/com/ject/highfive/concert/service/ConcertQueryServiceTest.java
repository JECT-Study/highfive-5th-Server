package com.ject.highfive.concert.service;

import static com.ject.highfive.support.TestClock.TODAY;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.willThrow;
import static org.mockito.Mockito.verifyNoInteractions;

import com.ject.highfive.band.entity.Band;
import com.ject.highfive.band.entity.BandGenre;
import com.ject.highfive.band.entity.BandStatus;
import com.ject.highfive.band.repository.BandGenreRepository;
import com.ject.highfive.band.repository.BandRepository;
import com.ject.highfive.band.service.BandMemberCounter;
import com.ject.highfive.code.entity.GenreCode;
import com.ject.highfive.concert.dto.ConcertDetailResponse;
import com.ject.highfive.concert.dto.LineupResponse;
import com.ject.highfive.concert.entity.Concert;
import com.ject.highfive.concert.entity.ConcertStatus;
import com.ject.highfive.concert.entity.ConcertTeam;
import com.ject.highfive.concert.entity.ConcertTeamStatus;
import com.ject.highfive.concert.entity.Genre;
import com.ject.highfive.concert.entity.SetlistItem;
import com.ject.highfive.concert.entity.SetlistSongType;
import com.ject.highfive.concert.exception.ConcertErrorCode;
import com.ject.highfive.concert.repository.ConcertRepository;
import com.ject.highfive.concert.repository.ConcertTeamRepository;
import com.ject.highfive.concert.repository.SetlistItemRepository;
import com.ject.highfive.global.exception.AuthErrorCode;
import com.ject.highfive.global.exception.BusinessException;
import com.ject.highfive.recruit.entity.RecruitPost;
import com.ject.highfive.recruit.entity.RecruitPostStatus;
import com.ject.highfive.recruit.entity.TeamType;
import com.ject.highfive.recruit.entity.WantedCareerLevel;
import com.ject.highfive.recruit.repository.RecruitPostRepository;
import com.ject.highfive.support.BandFixture;
import com.ject.highfive.support.TestClock;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

@ExtendWith(MockitoExtension.class)
class ConcertQueryServiceTest {

  private static final Long CONCERT_ID = 12L;
  private static final Long USER_ID = 10L;
  private static final Long HOST_BAND_ID = 3L;

  @Mock ConcertRepository concertRepository;
  @Mock ConcertTeamRepository concertTeamRepository;
  @Mock RecruitPostRepository recruitPostRepository;
  @Mock ConcertPermissionChecker concertPermissionChecker;
  @Mock BandRepository bandRepository;
  @Mock BandGenreRepository bandGenreRepository;
  @Mock BandMemberCounter bandMemberCounter;
  @Mock SetlistItemRepository setlistItemRepository;
  @Spy Clock clock = TestClock.fixed();
  @InjectMocks ConcertQueryService service;

  private Concert givenConcert() {
    Concert concert =
        Concert.builder()
            .hostBandId(HOST_BAND_ID)
            .createdBy(1L)
            .title("겨울 합동공연")
            .recruitTeamCount(3)
            .performDate(LocalDate.of(2999, 12, 20))
            .genres(List.of(Genre.INDIE, Genre.ROCK, Genre.ETC))
            .genreCustomName("시티팝")
            .build();
    ReflectionTestUtils.setField(concert, "id", CONCERT_ID);
    ReflectionTestUtils.setField(concert, "version", 3L);
    ReflectionTestUtils.setField(concert, "updatedAt", LocalDateTime.of(2026, 11, 11, 14, 2));
    given(concertRepository.findWithoutLockByIdAndDeletedAtIsNull(CONCERT_ID))
        .willReturn(Optional.of(concert));
    return concert;
  }

  private RecruitPost givenPost(Concert concert, LocalDate deadline) {
    RecruitPost post =
        RecruitPost.builder()
            .concert(concert)
            .authorUserId(1L)
            .wantedCareerLevel(WantedCareerLevel.Y1_TO_3)
            .teamTypes(List.of(TeamType.FIRST_PERFORMANCE))
            .deadline(deadline)
            .description("함께할 팀을 찾습니다.")
            .build();
    ReflectionTestUtils.setField(post, "id", 5L);
    given(recruitPostRepository.findByConcertIdAndDeletedAtIsNull(CONCERT_ID))
        .willReturn(Optional.of(post));
    return post;
  }

  private void givenParticipating(Long... bandIds) {
    given(concertPermissionChecker.checkParticipant(CONCERT_ID, USER_ID))
        .willReturn(Set.of(bandIds));
  }

  private void givenJoinedGuestTeams(long count) {
    given(
            concertTeamRepository.countByConcertIdAndStatusAndBandIdNot(
                CONCERT_ID, ConcertTeamStatus.JOINED, HOST_BAND_ID))
        .willReturn(count);
  }

  // 공고 없는 공연. 서비스는 공고가 없어도 합류 팀 수를 읽는다
  private void givenNoPost() {
    given(recruitPostRepository.findByConcertIdAndDeletedAtIsNull(CONCERT_ID))
        .willReturn(Optional.empty());
    givenJoinedGuestTeams(0);
  }

  @Test
  @DisplayName("공연 정보를 그대로 담고 장르는 선언 순서, 미정 값은 null이다")
  void mapsConcertFields() {
    givenConcert();
    givenParticipating(3L);
    givenNoPost();

    ConcertDetailResponse response = service.getDetail(CONCERT_ID, USER_ID);

    assertThat(response.concertId()).isEqualTo(CONCERT_ID);
    assertThat(response.title()).isEqualTo("겨울 합동공연");
    assertThat(response.genres()).containsExactly(Genre.ROCK, Genre.INDIE, Genre.ETC);
    assertThat(response.genreCustomName()).isEqualTo("시티팝");
    assertThat(response.recruitTeamCount()).isEqualTo(3);
    assertThat(response.performDate()).isEqualTo(LocalDate.of(2999, 12, 20));
    assertThat(response.startTime()).isNull();
    assertThat(response.place()).isNull();
    assertThat(response.status()).isEqualTo(ConcertStatus.PREPARING);
    assertThat(response.hostBandId()).isEqualTo(HOST_BAND_ID);
    assertThat(response.version()).isEqualTo(3L);
    assertThat(response.updatedAt()).isEqualTo(LocalDateTime.of(2026, 11, 11, 14, 2));
  }

  @Test
  @DisplayName("myBandIds는 오름차순이다")
  void myBandIdsSorted() {
    givenConcert();
    givenParticipating(4L, 3L);
    givenNoPost();

    assertThat(service.getDetail(CONCERT_ID, USER_ID).myBandIds()).containsExactly(3L, 4L);
  }

  @Test
  @DisplayName("주최 밴드의 대표자는 isHostLeader와 isTeamLeader가 둘 다 true다")
  void hostLeaderIsAlsoTeamLeader() {
    givenConcert();
    givenParticipating(HOST_BAND_ID);
    givenNoPost();
    given(concertPermissionChecker.isLeader(USER_ID, HOST_BAND_ID)).willReturn(true);

    ConcertDetailResponse.MyPermissions permissions =
        service.getDetail(CONCERT_ID, USER_ID).myPermissions();

    assertThat(permissions.isHostLeader()).isTrue();
    assertThat(permissions.isTeamLeader()).isTrue();
  }

  @Test
  @DisplayName("주최 밴드의 팀원은 둘 다 false다")
  void hostMemberHasNoPermissions() {
    givenConcert();
    givenParticipating(HOST_BAND_ID);
    givenNoPost();

    ConcertDetailResponse.MyPermissions permissions =
        service.getDetail(CONCERT_ID, USER_ID).myPermissions();

    assertThat(permissions.isHostLeader()).isFalse();
    assertThat(permissions.isTeamLeader()).isFalse();
  }

  @Test
  @DisplayName("참여 팀(주최 아님)의 대표자는 isTeamLeader만 true다")
  void guestTeamLeader() {
    givenConcert();
    givenParticipating(4L);
    givenNoPost();
    given(concertPermissionChecker.isLeader(USER_ID, HOST_BAND_ID)).willReturn(false);
    given(concertPermissionChecker.isLeader(USER_ID, 4L)).willReturn(true);

    ConcertDetailResponse.MyPermissions permissions =
        service.getDetail(CONCERT_ID, USER_ID).myPermissions();

    assertThat(permissions.isHostLeader()).isFalse();
    assertThat(permissions.isTeamLeader()).isTrue();
  }

  @Test
  @DisplayName("두 팀에 속해 한 곳만 대표자여도 isTeamLeader는 true다")
  void leaderOfOneOfTwoTeams() {
    givenConcert();
    givenParticipating(HOST_BAND_ID, 4L);
    givenNoPost();
    given(concertPermissionChecker.isLeader(USER_ID, HOST_BAND_ID)).willReturn(false);
    given(concertPermissionChecker.isLeader(USER_ID, 4L)).willReturn(true);

    assertThat(service.getDetail(CONCERT_ID, USER_ID).myPermissions().isTeamLeader()).isTrue();
  }

  @Test
  @DisplayName("끝난 공연이어도 역할대로 내려온다")
  void endedConcertKeepsRole() {
    Concert concert = givenConcert();
    ReflectionTestUtils.setField(concert, "performDate", TODAY.minusDays(1));
    givenParticipating(HOST_BAND_ID);
    givenNoPost();
    given(concertPermissionChecker.isLeader(USER_ID, HOST_BAND_ID)).willReturn(true);

    ConcertDetailResponse.MyPermissions permissions =
        service.getDetail(CONCERT_ID, USER_ID).myPermissions();

    assertThat(permissions.isHostLeader()).isTrue();
    assertThat(permissions.isTeamLeader()).isTrue();
  }

  @Test
  @DisplayName("공고가 없거나 삭제됐으면 recruitment는 null이다")
  void noRecruitPost() {
    givenConcert();
    givenParticipating(3L);
    givenNoPost();

    assertThat(service.getDetail(CONCERT_ID, USER_ID).recruitment()).isNull();
  }

  @Test
  @DisplayName("마감일이 오늘인 공고는 아직 RECRUITING이고 합류 팀 수(주최 제외)와 모집 팀 수, 고정 문의 수 0을 담는다")
  void recruitingPost() {
    Concert concert = givenConcert();
    givenParticipating(3L);
    givenPost(concert, TODAY);
    givenJoinedGuestTeams(1);

    ConcertDetailResponse.Recruitment recruitment =
        service.getDetail(CONCERT_ID, USER_ID).recruitment();

    assertThat(recruitment.recruitPostId()).isEqualTo(5L);
    assertThat(recruitment.status()).isEqualTo(RecruitPostStatus.RECRUITING);
    assertThat(recruitment.deadline()).isEqualTo(TODAY);
    assertThat(recruitment.joinedTeamCount()).isEqualTo(1);
    assertThat(recruitment.recruitTeamCount()).isEqualTo(3);
    assertThat(recruitment.newInquiryCount()).isZero();
  }

  @Test
  @DisplayName("마감일이 어제인 공고는 CLOSED이고 recruitment는 그대로 있다")
  void closedPost() {
    Concert concert = givenConcert();
    givenParticipating(3L);
    givenPost(concert, TODAY.minusDays(1));
    givenJoinedGuestTeams(0);

    assertThat(service.getDetail(CONCERT_ID, USER_ID).recruitment().status())
        .isEqualTo(RecruitPostStatus.CLOSED);
  }

  @Test
  @DisplayName("공연이 없으면 권한 검사 전에 CONCERT_001이다")
  void missingConcertIsNotFound() {
    given(concertRepository.findWithoutLockByIdAndDeletedAtIsNull(CONCERT_ID))
        .willReturn(Optional.empty());

    assertThatThrownBy(() -> service.getDetail(CONCERT_ID, USER_ID))
        .isInstanceOf(BusinessException.class)
        .extracting("errorCode")
        .isEqualTo(ConcertErrorCode.CONCERT_NOT_FOUND);
    verifyNoInteractions(concertPermissionChecker, recruitPostRepository, concertTeamRepository);
  }

  @Test
  @DisplayName("참여 팀 멤버가 아니면 AUTH_005이고 공고·팀 수는 읽지 않는다")
  void nonParticipantRejected() {
    givenConcert();
    willThrow(new BusinessException(AuthErrorCode.FORBIDDEN))
        .given(concertPermissionChecker)
        .checkParticipant(CONCERT_ID, USER_ID);

    assertThatThrownBy(() -> service.getDetail(CONCERT_ID, USER_ID))
        .isInstanceOf(BusinessException.class)
        .extracting("errorCode")
        .isEqualTo(AuthErrorCode.FORBIDDEN);
    verifyNoInteractions(recruitPostRepository, concertTeamRepository);
  }

  private ConcertTeam team(Long id, Long bandId, Integer lineupOrder) {
    ConcertTeam team = ConcertTeam.builder().bandId(bandId).lineupOrder(lineupOrder).build();
    ReflectionTestUtils.setField(team, "id", id);
    return team;
  }

  private Band band(Long id, String name) {
    Band band = BandFixture.band(name);
    ReflectionTestUtils.setField(band, "id", id);
    return band;
  }

  private SetlistItem song(Long teamId, String title, int order) {
    return SetlistItem.builder()
        .concertTeamId(teamId)
        .songType(SetlistSongType.ORIGINAL)
        .songTitle(title)
        .playOrder(order)
        .build();
  }

  private void givenLineup(ConcertTeam... teams) {
    given(concertTeamRepository.findLineup(CONCERT_ID, ConcertTeamStatus.JOINED))
        .willReturn(List.of(teams));
  }

  private void givenBands(Band... bands) {
    given(bandRepository.findAllByIdInAndStatus(anyCollection(), eq(BandStatus.ACTIVE)))
        .willReturn(List.of(bands));
  }

  @Test
  @DisplayName("팀은 조회된 라인업 순서 그대로이고 주최 팀 표시, 밴드 정보, 장르(없으면 빈 배열)를 담는다")
  void mapsTeamsInLineupOrder() {
    givenConcert();
    givenParticipating(3L);
    givenLineup(team(21L, 3L, 1), team(22L, 4L, null));
    Band host = band(3L, "새벽세시");
    givenBands(host, band(4L, "토요일밤"));
    given(bandGenreRepository.findAllByBandIdInOrderByIdAsc(anyCollection()))
        .willReturn(
            List.of(
                new BandGenre(host, GenreCode.ROCK, null),
                new BandGenre(host, GenreCode.INDIE, null),
                new BandGenre(host, GenreCode.ETC, "시티팝")));
    given(bandMemberCounter.countActiveMembers(anyCollection())).willReturn(Map.of(3L, 4));

    LineupResponse response = service.getLineup(CONCERT_ID, USER_ID);

    assertThat(response.teams())
        .extracting(LineupResponse.TeamEntry::concertTeamId)
        .containsExactly(21L, 22L);
    assertThat(response.teams())
        .extracting(LineupResponse.TeamEntry::lineupOrder)
        .containsExactly(1, null);
    assertThat(response.teams())
        .extracting(LineupResponse.TeamEntry::isHost)
        .containsExactly(true, false);
    LineupResponse.BandInfo hostInfo = response.teams().get(0).band();
    assertThat(hostInfo.bandId()).isEqualTo(3L);
    assertThat(hostInfo.name()).isEqualTo("새벽세시");
    assertThat(hostInfo.memberCount()).isEqualTo(4);
    assertThat(hostInfo.genres()).containsExactly(GenreCode.ROCK, GenreCode.INDIE, GenreCode.ETC);
    assertThat(hostInfo.genreCustomName()).isEqualTo("시티팝");
    assertThat(response.teams().get(1).band().genres()).isEmpty();
    assertThat(response.teams().get(1).band().genreCustomName()).isNull();
    // 집계 결과에 없는 밴드는 팀원 0명
    assertThat(response.teams().get(1).band().memberCount()).isZero();
  }

  @Test
  @DisplayName("미리보기는 앞 3곡 제목이고 전체 곡 수를 따로 준다. 곡이 없으면 빈 배열과 0이다")
  void previewIsFirstThreeSongs() {
    givenConcert();
    givenParticipating(3L);
    givenLineup(team(21L, 3L, 1), team(22L, 4L, 2), team(23L, 5L, 3));
    givenBands(band(3L, "가"), band(4L, "나"), band(5L, "다"));
    given(
            setlistItemRepository.findByConcertTeamIdInOrderByConcertTeamIdAscPlayOrderAsc(
                anyCollection()))
        .willReturn(
            List.of(
                song(21L, "곡1", 1),
                song(21L, "곡2", 2),
                song(21L, "곡3", 3),
                song(21L, "곡4", 4),
                song(21L, "곡5", 5),
                song(22L, "나곡1", 1),
                song(22L, "나곡2", 2)));

    LineupResponse response = service.getLineup(CONCERT_ID, USER_ID);

    assertThat(response.teams().get(0).setlistPreview()).containsExactly("곡1", "곡2", "곡3");
    assertThat(response.teams().get(0).setlistTotalCount()).isEqualTo(5);
    assertThat(response.teams().get(1).setlistPreview()).containsExactly("나곡1", "나곡2");
    assertThat(response.teams().get(1).setlistTotalCount()).isEqualTo(2);
    assertThat(response.teams().get(2).setlistPreview()).isEmpty();
    assertThat(response.teams().get(2).setlistTotalCount()).isZero();
  }

  @Test
  @DisplayName("빈 자리 수는 모집 팀 수에서 주최 팀을 뺀 합류 팀 수를 뺀 값이다")
  void emptySlotCount() {
    givenConcert();
    givenParticipating(3L);
    givenLineup(team(21L, 3L, 1), team(22L, 4L, 2));
    givenBands(band(3L, "가"), band(4L, "나"));

    assertThat(service.getLineup(CONCERT_ID, USER_ID).emptySlotCount()).isEqualTo(2);
  }

  @Test
  @DisplayName("합류한 게스트 팀이 모집 팀 수보다 많아도 빈 자리 수는 0이다")
  void emptySlotCountNeverNegative() {
    givenConcert();
    givenParticipating(3L);
    givenLineup(
        team(21L, 3L, 1), team(22L, 4L, 2), team(23L, 5L, 3), team(24L, 6L, 4), team(25L, 7L, 5));
    givenBands(band(3L, "가"), band(4L, "나"), band(5L, "다"), band(6L, "라"), band(7L, "마"));

    assertThat(service.getLineup(CONCERT_ID, USER_ID).emptySlotCount()).isZero();
  }

  @Test
  @DisplayName("삭제된 밴드의 팀은 teams에서 빠지지만 빈 자리 계산에는 센다")
  void deletedBandTeamIsHiddenButStillCounted() {
    givenConcert();
    givenParticipating(3L);
    givenLineup(team(21L, 3L, 1), team(22L, 4L, 2), team(23L, 5L, 3));
    givenBands(band(3L, "가"), band(5L, "다"));

    LineupResponse response = service.getLineup(CONCERT_ID, USER_ID);

    assertThat(response.teams())
        .extracting(LineupResponse.TeamEntry::concertTeamId)
        .containsExactly(21L, 23L);
    assertThat(response.emptySlotCount()).isEqualTo(1);
  }

  @Test
  @DisplayName("팀이 없으면 teams는 빈 배열이고 빈 자리는 모집 팀 수 그대로다")
  void noTeams() {
    givenConcert();
    givenParticipating(3L);
    givenLineup();

    LineupResponse response = service.getLineup(CONCERT_ID, USER_ID);

    assertThat(response.teams()).isEmpty();
    assertThat(response.emptySlotCount()).isEqualTo(3);
  }

  @Test
  @DisplayName("라인업도 공연이 없으면 권한 검사 전에 CONCERT_001이다")
  void lineupMissingConcertIsNotFound() {
    given(concertRepository.findWithoutLockByIdAndDeletedAtIsNull(CONCERT_ID))
        .willReturn(Optional.empty());

    assertThatThrownBy(() -> service.getLineup(CONCERT_ID, USER_ID))
        .isInstanceOf(BusinessException.class)
        .extracting("errorCode")
        .isEqualTo(ConcertErrorCode.CONCERT_NOT_FOUND);
    verifyNoInteractions(
        concertPermissionChecker, concertTeamRepository, bandRepository, setlistItemRepository);
  }

  @Test
  @DisplayName("라인업은 참여 팀 멤버가 아니면 AUTH_005이고 팀·밴드·곡은 읽지 않는다")
  void lineupNonParticipantRejected() {
    givenConcert();
    willThrow(new BusinessException(AuthErrorCode.FORBIDDEN))
        .given(concertPermissionChecker)
        .checkParticipant(CONCERT_ID, USER_ID);

    assertThatThrownBy(() -> service.getLineup(CONCERT_ID, USER_ID))
        .isInstanceOf(BusinessException.class)
        .extracting("errorCode")
        .isEqualTo(AuthErrorCode.FORBIDDEN);
    verifyNoInteractions(concertTeamRepository, bandRepository, setlistItemRepository);
  }
}
