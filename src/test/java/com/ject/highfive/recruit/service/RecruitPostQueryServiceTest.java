package com.ject.highfive.recruit.service;

import static com.ject.highfive.support.TestClock.TODAY;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

import com.ject.highfive.band.entity.Band;
import com.ject.highfive.band.entity.BandGenre;
import com.ject.highfive.band.entity.BandMemberStatus;
import com.ject.highfive.band.entity.BandRegionDistrict;
import com.ject.highfive.band.entity.BandRole;
import com.ject.highfive.band.entity.BandStatus;
import com.ject.highfive.band.repository.BandGenreRepository;
import com.ject.highfive.band.repository.BandMemberRepository;
import com.ject.highfive.band.repository.BandRegionDistrictRepository;
import com.ject.highfive.band.repository.BandRepository;
import com.ject.highfive.band.service.BandMemberCounter;
import com.ject.highfive.code.entity.CareerLevel;
import com.ject.highfive.code.entity.GenreCode;
import com.ject.highfive.code.entity.RegionCode;
import com.ject.highfive.concert.entity.Concert;
import com.ject.highfive.concert.entity.ConcertTeam;
import com.ject.highfive.concert.entity.ConcertTeamStatus;
import com.ject.highfive.concert.entity.Genre;
import com.ject.highfive.concert.entity.SetlistItem;
import com.ject.highfive.concert.entity.SetlistSongType;
import com.ject.highfive.concert.repository.ConcertTeamRepository;
import com.ject.highfive.concert.repository.JoinedTeamCount;
import com.ject.highfive.concert.repository.SetlistItemRepository;
import com.ject.highfive.concert.service.ConcertPermissionChecker;
import com.ject.highfive.global.common.response.PageResponse;
import com.ject.highfive.global.exception.BusinessException;
import com.ject.highfive.recruit.dto.BandSearchRequest;
import com.ject.highfive.recruit.dto.BandSummaryResponse;
import com.ject.highfive.recruit.dto.RecruitPostDetailResponse;
import com.ject.highfive.recruit.dto.RecruitPostSearchRequest;
import com.ject.highfive.recruit.dto.RecruitPostSummaryResponse;
import com.ject.highfive.recruit.entity.RecruitPost;
import com.ject.highfive.recruit.entity.RecruitPostStatus;
import com.ject.highfive.recruit.entity.TeamType;
import com.ject.highfive.recruit.entity.WantedCareerLevel;
import com.ject.highfive.recruit.exception.RecruitErrorCode;
import com.ject.highfive.recruit.repository.RecruitPostFavoriteRepository;
import com.ject.highfive.recruit.repository.RecruitPostRepository;
import com.ject.highfive.support.BandFixture;
import com.ject.highfive.support.TestClock;
import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.test.util.ReflectionTestUtils;

@ExtendWith(MockitoExtension.class)
class RecruitPostQueryServiceTest {

  private static final Long USER_ID = 7L;
  private static final RecruitPostSearchRequest NO_CONDITION =
      new RecruitPostSearchRequest(null, null, null, null, false);

  @Mock RecruitPostRepository recruitPostRepository;
  @Mock ConcertTeamRepository concertTeamRepository;
  @Mock RecruitPostFavoriteRepository favoriteRepository;
  @Mock BandRepository bandRepository;
  @Mock BandGenreRepository bandGenreRepository;
  @Mock BandRegionDistrictRepository bandRegionDistrictRepository;
  @Mock BandMemberCounter bandMemberCounter;
  @Mock BandMemberRepository bandMemberRepository;
  @Mock ConcertPermissionChecker permissionChecker;
  @Mock SetlistItemRepository setlistItemRepository;
  @Spy Clock clock = TestClock.fixed();
  @InjectMocks RecruitPostQueryService service;

  // band(...)로 만든 밴드의 장르 행. 밴드 장르 조회가 이 목록을 돌려준다
  private final List<BandGenre> bandGenres = new ArrayList<>();
  private final List<SetlistItem> setlistItems = new ArrayList<>();

  private RecruitPost post(Long postId, Long concertId, LocalDate deadline) {
    Concert concert =
        Concert.builder()
            .hostBandId(3L)
            .createdBy(1L)
            .title("겨울 합동공연")
            .recruitTeamCount(3)
            .performDate(LocalDate.of(2999, 12, 20))
            .region("SEOUL")
            .genres(List.of(Genre.INDIE, Genre.ROCK, Genre.ETC))
            .genreCustomName("시티팝")
            .build();
    ReflectionTestUtils.setField(concert, "id", concertId);
    RecruitPost post =
        RecruitPost.builder()
            .concert(concert)
            .authorUserId(10L)
            .wantedCareerLevel(WantedCareerLevel.Y1_TO_3)
            .teamTypes(List.of(TeamType.ANYONE))
            .deadline(deadline)
            .description("소개")
            .build();
    ReflectionTestUtils.setField(post, "id", postId);
    return post;
  }

  private JoinedTeamCount count(Long concertId, long joined) {
    return new JoinedTeamCount() {
      @Override
      public Long getConcertId() {
        return concertId;
      }

      @Override
      public Long getJoinedTeamCount() {
        return joined;
      }
    };
  }

  @SuppressWarnings("unchecked")
  private void givenPage(List<RecruitPost> posts, Pageable pageable, long total) {
    given(recruitPostRepository.findAll(any(Specification.class), any(Pageable.class)))
        .willReturn(new PageImpl<>(posts, pageable, total));
  }

  @Test
  @DisplayName("공고·공연 값과 합류 팀 수·찜 여부를 묶어 응답을 만든다")
  void searchBuildsSummaries() {
    RecruitPost favorited = post(5L, 12L, LocalDate.of(2999, 12, 1));
    RecruitPost notFavorited = post(9L, 15L, LocalDate.of(2999, 12, 1));
    givenPage(List.of(favorited, notFavorited), PageRequest.of(0, 10), 2);
    given(
            concertTeamRepository.countGuestTeamsByConcertIds(
                anyCollection(), eq(ConcertTeamStatus.JOINED)))
        .willReturn(List.of(count(12L, 2)));
    given(favoriteRepository.findRecruitPostIdsByUserId(eq(USER_ID), anyCollection()))
        .willReturn(Set.of(5L));

    PageResponse<RecruitPostSummaryResponse> result = service.search(NO_CONDITION, 1, 10, USER_ID);

    RecruitPostSummaryResponse first = result.content().get(0);
    assertThat(first.recruitPostId()).isEqualTo(5L);
    assertThat(first.concertId()).isEqualTo(12L);
    assertThat(first.title()).isEqualTo("겨울 합동공연");
    assertThat(first.genres()).containsExactly(Genre.ROCK, Genre.INDIE, Genre.ETC); // enum 선언 순서
    assertThat(first.genreCustomName()).isEqualTo("시티팝");
    assertThat(first.region()).isEqualTo("SEOUL");
    assertThat(first.wantedCareerLevel()).isEqualTo(WantedCareerLevel.Y1_TO_3);
    assertThat(first.status()).isEqualTo(RecruitPostStatus.RECRUITING);
    assertThat(first.joinedTeamCount()).isEqualTo(2);
    assertThat(first.recruitTeamCount()).isEqualTo(3);
    assertThat(first.isFavorite()).isTrue();
    assertThat(first.isMine()).isFalse();

    RecruitPostSummaryResponse second = result.content().get(1);
    assertThat(second.joinedTeamCount()).isZero(); // 팀 수 결과에 없는 공연
    assertThat(second.isFavorite()).isFalse();
    assertThat(result.page()).isEqualTo(1);
    assertThat(result.totalElements()).isEqualTo(2);
  }

  @Test
  @DisplayName("목록: 내가 대표자인 밴드가 주최한 공고만 isMine이고, 마감된 공고여도 true다")
  void searchMarksMineByLeaderHostBands() {
    RecruitPost mineClosed = post(5L, 12L, LocalDate.of(2000, 1, 1));
    RecruitPost others = post(9L, 15L, LocalDate.of(2999, 12, 1));
    ReflectionTestUtils.setField(mineClosed.getConcert(), "hostBandId", 30L);
    ReflectionTestUtils.setField(others.getConcert(), "hostBandId", 40L);
    givenPage(List.of(mineClosed, others), PageRequest.of(0, 10), 2);
    given(
            bandMemberRepository.findLeaderBandIds(
                eq(USER_ID),
                anyCollection(),
                eq(BandRole.LEADER),
                eq(BandMemberStatus.ACTIVE),
                eq(BandStatus.ACTIVE)))
        .willReturn(Set.of(30L));

    PageResponse<RecruitPostSummaryResponse> result = service.search(NO_CONDITION, 1, 10, USER_ID);

    assertThat(result.content())
        .extracting(RecruitPostSummaryResponse::isMine)
        .containsExactly(true, false);
  }

  @Test
  @DisplayName("목록: 로그인하지 않았으면 대표자 조회 없이 isMine이 false다")
  void searchWithoutLoginIsNotMine() {
    givenPage(List.of(post(5L, 12L, LocalDate.of(2999, 12, 1))), PageRequest.of(0, 10), 1);

    PageResponse<RecruitPostSummaryResponse> result = service.search(NO_CONDITION, 1, 10, null);

    assertThat(result.content().get(0).isMine()).isFalse();
    verifyNoInteractions(bandMemberRepository);
  }

  @Test
  @DisplayName("마감일이 지났거나 직접 마감한 공고는 CLOSED로 내려준다")
  void searchComputesClosedStatus() {
    RecruitPost deadlinePassed = post(5L, 12L, LocalDate.of(2000, 1, 1));
    RecruitPost manuallyClosed = post(9L, 15L, LocalDate.of(2999, 12, 1));
    manuallyClosed.close();
    givenPage(List.of(deadlinePassed, manuallyClosed), PageRequest.of(0, 10), 2);

    PageResponse<RecruitPostSummaryResponse> result = service.search(NO_CONDITION, 1, 10, USER_ID);

    assertThat(result.content())
        .extracting(RecruitPostSummaryResponse::status)
        .containsOnly(RecruitPostStatus.CLOSED);
  }

  @Test
  @DisplayName("1부터 센 page를 0부터로 바꾸고 최신 등록순 정렬을 붙여 조회한다")
  void searchPassesPageAndLatestSort() {
    givenPage(List.of(), PageRequest.of(1, 20), 0);

    service.search(NO_CONDITION, 2, 20, USER_ID);

    @SuppressWarnings("unchecked")
    ArgumentCaptor<Pageable> captor = ArgumentCaptor.forClass(Pageable.class);
    verify(recruitPostRepository).findAll(any(Specification.class), captor.capture());
    assertThat(captor.getValue().getPageNumber()).isEqualTo(1);
    assertThat(captor.getValue().getPageSize()).isEqualTo(20);
    assertThat(captor.getValue().getSort())
        .isEqualTo(Sort.by(Sort.Order.desc("createdAt"), Sort.Order.desc("id")));
  }

  @Test
  @DisplayName("결과가 없으면 합류 팀 수·찜 조회를 하지 않는다")
  void emptyPageSkipsSideQueries() {
    givenPage(List.of(), PageRequest.of(0, 10), 0);

    PageResponse<RecruitPostSummaryResponse> result = service.search(NO_CONDITION, 1, 10, USER_ID);

    assertThat(result.content()).isEmpty();
    verifyNoInteractions(concertTeamRepository, favoriteRepository);
  }

  @Test
  @DisplayName("페이지가 결과 범위를 넘으면 내용은 비어도 전체 개수는 유지한다")
  void pageBeyondResultsKeepsTotal() {
    givenPage(List.of(), PageRequest.of(4, 10), 3);

    PageResponse<RecruitPostSummaryResponse> result = service.search(NO_CONDITION, 5, 10, USER_ID);

    assertThat(result.content()).isEmpty();
    assertThat(result.page()).isEqualTo(5);
    assertThat(result.totalElements()).isEqualTo(3);
    assertThat(result.hasNext()).isFalse();
  }

  private static final Long POST_ID = 5L;
  private static final Long CONCERT_ID = 12L;
  private static final LocalDate OPEN_DEADLINE = TODAY.plusDays(10);

  private ConcertTeam team(Long id, Concert concert, Long bandId, Integer lineupOrder) {
    ConcertTeam team =
        ConcertTeam.builder().concert(concert).bandId(bandId).lineupOrder(lineupOrder).build();
    ReflectionTestUtils.setField(team, "id", id);
    return team;
  }

  // 장르는 넘긴 순서대로 BandGenre 행이 된다
  private Band band(Long id, String name, GenreCode... genres) {
    Band band = BandFixture.band(name);
    ReflectionTestUtils.setField(band, "id", id);
    for (GenreCode genre : genres) {
      bandGenres.add(new BandGenre(band, genre, genre == GenreCode.ETC ? "시티팝" : null));
    }
    return band;
  }

  // bands는 살아 있는 밴드 조회 결과. 삭제된 밴드는 넘기지 않는다
  private RecruitPostDetailResponse detail(
      RecruitPost post, List<ConcertTeam> teams, Band... bands) {
    given(
            recruitPostRepository.findWithConcertByIdAndDeletedAtIsNullAndConcertDeletedAtIsNull(
                POST_ID))
        .willReturn(Optional.of(post));
    given(concertTeamRepository.findLineup(CONCERT_ID, ConcertTeamStatus.JOINED)).willReturn(teams);
    given(bandRepository.findAllByIdInAndStatus(anyCollection(), eq(BandStatus.ACTIVE)))
        .willReturn(List.of(bands));
    given(
            setlistItemRepository.findByConcertTeamIdInOrderByConcertTeamIdAscPlayOrderAsc(
                anyCollection()))
        .willReturn(setlistItems);
    if (bands.length > 0) {
      given(bandGenreRepository.findAllByBandIdInOrderByIdAsc(anyCollection()))
          .willReturn(bandGenres);
    }
    return service.getDetail(POST_ID, USER_ID);
  }

  @Test
  @DisplayName("팀은 라인업 조회가 준 순서 그대로 나오고 주최 팀이 표시된다")
  void teamsKeepLineupOrder() {
    given(bandMemberCounter.countActiveMembers(anyCollection())).willReturn(Map.of(3L, 4));
    RecruitPost post = post(POST_ID, CONCERT_ID, OPEN_DEADLINE);
    Concert concert = post.getConcert();

    RecruitPostDetailResponse response =
        detail(
            post,
            List.of(
                team(21L, concert, 3L, 1),
                team(24L, concert, 4L, 2),
                team(22L, concert, 1L, null),
                team(23L, concert, 2L, null)),
            band(1L, "새벽세시"),
            band(2L, "노을"),
            band(3L, "소음공장", GenreCode.ROCK, GenreCode.INDIE, GenreCode.ETC),
            band(4L, "블루노트"));

    assertThat(response.teams()).extracting(t -> t.band().bandId()).containsExactly(3L, 4L, 1L, 2L);
    assertThat(response.teams())
        .extracting(RecruitPostDetailResponse.TeamInfo::isHost)
        .containsExactly(true, false, false, false);
    RecruitPostDetailResponse.BandInfo host = response.teams().get(0).band();
    assertThat(host.name()).isEqualTo("소음공장");
    assertThat(host.genres()).containsExactly(GenreCode.ROCK, GenreCode.INDIE, GenreCode.ETC);
    assertThat(host.genreCustomName()).isEqualTo("시티팝");
    assertThat(host.memberCount()).isEqualTo(4);
    assertThat(response.teams().get(1).band().genres()).isEmpty();
    assertThat(response.teams().get(1).band().genreCustomName()).isNull();
    // 집계 결과에 없는 밴드는 팀원 0명
    assertThat(response.teams().get(1).band().memberCount()).isZero();
  }

  @Test
  @DisplayName("합류 팀 수는 주최 팀을 빼고 세고, 모집 팀 수는 공연 값이다")
  void joinedTeamCountExcludesHost() {
    RecruitPost post = post(POST_ID, CONCERT_ID, OPEN_DEADLINE);
    Concert concert = post.getConcert();

    RecruitPostDetailResponse response =
        detail(
            post,
            List.of(team(21L, concert, 3L, 1), team(22L, concert, 1L, 2)),
            band(3L, "소음공장"),
            band(1L, "새벽세시"));

    assertThat(response.joinedTeamCount()).isEqualTo(1);
    assertThat(response.recruitTeamCount()).isEqualTo(3);
  }

  @Test
  @DisplayName("삭제된 밴드의 팀은 teams에서 빠지지만 합류 팀 수에는 센다")
  void deletedBandExcludedButCounted() {
    RecruitPost post = post(POST_ID, CONCERT_ID, OPEN_DEADLINE);
    Concert concert = post.getConcert();

    RecruitPostDetailResponse response =
        detail(
            post, List.of(team(21L, concert, 3L, 1), team(22L, concert, 99L, 2)), band(3L, "소음공장"));

    assertThat(response.teams()).extracting(t -> t.band().bandId()).containsExactly(3L);
    assertThat(response.joinedTeamCount()).isEqualTo(1);
  }

  @Test
  @DisplayName("마감일이 지났으면 CLOSED이고 문의할 수 없다")
  void closedPostCannotInquire() {
    RecruitPostDetailResponse response =
        detail(post(POST_ID, CONCERT_ID, TODAY.minusDays(1)), List.of());

    assertThat(response.status()).isEqualTo(RecruitPostStatus.CLOSED);
    assertThat(response.canInquire()).isFalse();
  }

  @Test
  @DisplayName("마감일이 오늘이면 아직 모집 중이고 문의할 수 있다 (D10)")
  void deadlineTodayStillRecruiting() {
    RecruitPostDetailResponse response = detail(post(POST_ID, CONCERT_ID, TODAY), List.of());

    assertThat(response.status()).isEqualTo(RecruitPostStatus.RECRUITING);
    assertThat(response.canInquire()).isTrue();
  }

  @Test
  @DisplayName("직접 마감한 공고는 마감일이 남아도 CLOSED이고 문의할 수 없다")
  void manuallyClosedCannotInquire() {
    RecruitPost post = post(POST_ID, CONCERT_ID, OPEN_DEADLINE);
    post.close();

    RecruitPostDetailResponse response = detail(post, List.of());

    assertThat(response.status()).isEqualTo(RecruitPostStatus.CLOSED);
    assertThat(response.canInquire()).isFalse();
  }

  @Test
  @DisplayName("주최 밴드 대표자면 isMine이 true이고 문의할 수 없다")
  void leaderIsMineAndCannotInquire() {
    given(permissionChecker.isLeader(USER_ID, 3L)).willReturn(true);

    RecruitPostDetailResponse open = detail(post(POST_ID, CONCERT_ID, OPEN_DEADLINE), List.of());
    assertThat(open.isMine()).isTrue();
    assertThat(open.canInquire()).isFalse();
  }

  @Test
  @DisplayName("마감된 공고도 대표자면 isMine이 true다")
  void leaderIsMineOnClosedPost() {
    given(permissionChecker.isLeader(USER_ID, 3L)).willReturn(true);

    RecruitPostDetailResponse response =
        detail(post(POST_ID, CONCERT_ID, TODAY.minusDays(1)), List.of());

    assertThat(response.isMine()).isTrue();
    assertThat(response.status()).isEqualTo(RecruitPostStatus.CLOSED);
  }

  @Test
  @DisplayName("주최 밴드의 팀원이면 isMine은 false이고 문의할 수 없다")
  void hostMemberCannotInquire() {
    given(
            bandMemberRepository.existsByBandIdAndUserIdAndStatusAndBandStatus(
                3L, USER_ID, BandMemberStatus.ACTIVE, BandStatus.ACTIVE))
        .willReturn(true);

    RecruitPostDetailResponse response =
        detail(post(POST_ID, CONCERT_ID, OPEN_DEADLINE), List.of());

    assertThat(response.isMine()).isFalse();
    assertThat(response.canInquire()).isFalse();
  }

  @Test
  @DisplayName("주최 밴드와 무관한 사용자는 모집 중이면 문의할 수 있다")
  void outsiderCanInquire() {
    RecruitPostDetailResponse response =
        detail(post(POST_ID, CONCERT_ID, OPEN_DEADLINE), List.of());

    assertThat(response.isMine()).isFalse();
    assertThat(response.canInquire()).isTrue();
  }

  @Test
  @DisplayName("찜한 공고면 isFavorite가 true다")
  void favoriteReflected() {
    given(favoriteRepository.findRecruitPostIdsByUserId(USER_ID, List.of(POST_ID)))
        .willReturn(Set.of(POST_ID));

    RecruitPostDetailResponse response =
        detail(post(POST_ID, CONCERT_ID, OPEN_DEADLINE), List.of());

    assertThat(response.isFavorite()).isTrue();
  }

  @Test
  @DisplayName("공고·공연 값이 그대로 담기고, 셋리스트는 빈 목록, isMine은 false다")
  void fieldsAndFixedValues() {
    RecruitPost post = post(POST_ID, CONCERT_ID, OPEN_DEADLINE);

    RecruitPostDetailResponse response =
        detail(post, List.of(team(21L, post.getConcert(), 3L, 1)), band(3L, "소음공장"));

    assertThat(response.recruitPostId()).isEqualTo(POST_ID);
    assertThat(response.deadline()).isEqualTo(OPEN_DEADLINE);
    assertThat(response.wantedCareerLevel()).isEqualTo(WantedCareerLevel.Y1_TO_3);
    assertThat(response.teamTypes()).containsExactly(TeamType.ANYONE);
    assertThat(response.description()).isEqualTo("소개");
    assertThat(response.concert().concertId()).isEqualTo(CONCERT_ID);
    assertThat(response.concert().title()).isEqualTo("겨울 합동공연");
    assertThat(response.concert().genres()).containsExactly(Genre.ROCK, Genre.INDIE, Genre.ETC);
    assertThat(response.concert().genreCustomName()).isEqualTo("시티팝");
    assertThat(response.concert().region()).isEqualTo("SEOUL");
    assertThat(response.teams().get(0).setlist()).isEmpty();
    assertThat(response.isMine()).isFalse();
    assertThat(response.isFavorite()).isFalse();
  }

  private SetlistItem setlistItem(
      Long teamId, SetlistSongType type, String title, String artist, int order) {
    return SetlistItem.builder()
        .concertTeamId(teamId)
        .songType(type)
        .songTitle(title)
        .artist(artist)
        .playOrder(order)
        .build();
  }

  @Test
  @DisplayName("팀마다 셋리스트가 곡 순서대로 담기고 자작곡의 비운 아티스트는 null이다")
  void setlistsAreFilledPerTeam() {
    RecruitPost post = post(POST_ID, CONCERT_ID, OPEN_DEADLINE);
    Concert concert = post.getConcert();
    setlistItems.add(setlistItem(21L, SetlistSongType.ORIGINAL, "새벽의 노래", null, 1));
    setlistItems.add(setlistItem(21L, SetlistSongType.SEARCHED, "Creep", "Radiohead", 2));
    setlistItems.add(setlistItem(24L, SetlistSongType.SEARCHED, "한숨", "이하이", 1));

    RecruitPostDetailResponse response =
        detail(
            post,
            List.of(
                team(21L, concert, 3L, 1), team(24L, concert, 4L, 2), team(25L, concert, 5L, 3)),
            band(3L, "소음공장"),
            band(4L, "새벽세시"),
            band(5L, "빈 셋리스트"));

    assertThat(response.teams().get(0).setlist())
        .extracting(
            RecruitPostDetailResponse.SetlistSong::songTitle,
            RecruitPostDetailResponse.SetlistSong::artist)
        .containsExactly(tuple("새벽의 노래", null), tuple("Creep", "Radiohead"));
    assertThat(response.teams().get(1).setlist())
        .extracting(RecruitPostDetailResponse.SetlistSong::songTitle)
        .containsExactly("한숨");
    assertThat(response.teams().get(2).setlist()).isEmpty();
  }

  @Test
  @DisplayName("미정인 공연 날짜·시간·장소·대관비·포스터는 null로 담긴다")
  void undecidedConcertFieldsAreNull() {
    RecruitPostDetailResponse.ConcertInfo concert =
        detail(post(POST_ID, CONCERT_ID, OPEN_DEADLINE), List.of()).concert();

    assertThat(concert.startTime()).isNull();
    assertThat(concert.endTime()).isNull();
    assertThat(concert.place()).isNull();
    assertThat(concert.address()).isNull();
    assertThat(concert.rentalFee()).isNull();
    assertThat(concert.posterImageUrl()).isNull();
  }

  @Test
  @DisplayName("공고가 없거나 삭제됐거나 공연이 삭제됐으면 RECRUIT_001")
  void notFound() {
    given(
            recruitPostRepository.findWithConcertByIdAndDeletedAtIsNullAndConcertDeletedAtIsNull(
                POST_ID))
        .willReturn(Optional.empty());

    assertThatThrownBy(() -> service.getDetail(POST_ID, USER_ID))
        .isInstanceOf(BusinessException.class)
        .extracting("errorCode")
        .isEqualTo(RecruitErrorCode.RECRUIT_POST_NOT_FOUND);
    verifyNoInteractions(concertTeamRepository, favoriteRepository);
  }

  private static final BandSearchRequest NO_BAND_CONDITION =
      new BandSearchRequest(null, null, null, null);

  @SuppressWarnings("unchecked")
  private void givenBandPage(List<Band> bands, Pageable pageable, long total) {
    given(bandRepository.findAll(any(Specification.class), any(Pageable.class)))
        .willReturn(new PageImpl<>(bands, pageable, total));
  }

  @Test
  @DisplayName("팀 검색은 밴드와 장르를 묶어 1부터 세는 페이지 응답과 팀 카드로 바꾼다")
  void searchBandsMapsToPageResponse() {
    Band dawn = band(1L, "새벽세시", GenreCode.ROCK, GenreCode.INDIE, GenreCode.ETC);
    givenBandPage(List.of(dawn), PageRequest.of(1, 2), 3);
    given(bandGenreRepository.findAllByBandIdInOrderByIdAsc(List.of(1L))).willReturn(bandGenres);
    given(bandMemberCounter.countActiveMembers(List.of(1L))).willReturn(Map.of(1L, 4));
    given(bandRegionDistrictRepository.findAllByBandIdInOrderByIdAsc(List.of(1L)))
        .willReturn(
            List.of(new BandRegionDistrict(dawn, "11440"), new BandRegionDistrict(dawn, "11500")));

    PageResponse<BandSummaryResponse> response = service.searchBands(NO_BAND_CONDITION, 2, 2);

    assertThat(response.content()).extracting(BandSummaryResponse::bandId).containsExactly(1L);
    assertThat(response.page()).isEqualTo(2);
    assertThat(response.size()).isEqualTo(2);
    assertThat(response.totalElements()).isEqualTo(3);
    assertThat(response.totalPages()).isEqualTo(2);
    assertThat(response.hasNext()).isFalse();
    BandSummaryResponse band = response.content().get(0);
    assertThat(band.name()).isEqualTo("새벽세시");
    assertThat(band.genres()).containsExactly(GenreCode.ROCK, GenreCode.INDIE, GenreCode.ETC);
    assertThat(band.genreCustomName()).isEqualTo("시티팝");
    assertThat(band.careerLevel()).isEqualTo(CareerLevel.Y1_TO_3);
    assertThat(band.activityRegion().sido()).isEqualTo(RegionCode.SEOUL);
    assertThat(band.activityRegion().allSigungu()).isFalse();
    assertThat(band.activityRegion().sigungu()).containsExactly("11440", "11500");
    assertThat(band.memberCount()).isEqualTo(4);
  }

  @Test
  @DisplayName("팀 검색은 \"OO 전체\" 밴드를 allSigungu true와 빈 sigungu로, 구 정보가 없는 밴드도 빈 배열로 돌려준다")
  void searchBandsMapsAllDistrict() {
    Band all = band(1L, "새벽세시");
    Band none = band(2L, "노을");
    givenBandPage(List.of(all, none), PageRequest.of(0, 10), 2);
    given(bandRegionDistrictRepository.findAllByBandIdInOrderByIdAsc(List.of(1L, 2L)))
        .willReturn(List.of(new BandRegionDistrict(all, "ALL")));

    PageResponse<BandSummaryResponse> response = service.searchBands(NO_BAND_CONDITION, 1, 10);

    assertThat(response.content().get(0).activityRegion().allSigungu()).isTrue();
    assertThat(response.content().get(0).activityRegion().sigungu()).isEmpty();
    assertThat(response.content().get(1).activityRegion().allSigungu()).isFalse();
    assertThat(response.content().get(1).activityRegion().sigungu()).isEmpty();
  }

  @Test
  @DisplayName("팀 검색에서 팀원 수 집계 결과에 없는 밴드는 팀원 0명이다")
  void searchBandsWithoutActiveMembersHasZeroCount() {
    givenBandPage(List.of(band(1L, "새벽세시"), band(2L, "노을")), PageRequest.of(0, 10), 2);
    given(bandGenreRepository.findAllByBandIdInOrderByIdAsc(List.of(1L, 2L))).willReturn(List.of());
    given(bandMemberCounter.countActiveMembers(List.of(1L, 2L))).willReturn(Map.of(1L, 3));

    PageResponse<BandSummaryResponse> response = service.searchBands(NO_BAND_CONDITION, 1, 10);

    assertThat(response.content())
        .extracting(BandSummaryResponse::memberCount)
        .containsExactly(3, 0);
  }

  @Test
  @DisplayName("팀 검색은 1부터 센 page를 0부터로 바꾸고 최신 등록순으로 조회하며, 결과가 없으면 장르를 조회하지 않는다")
  void searchBandsPassesPageAndLatestSort() {
    givenBandPage(List.of(), PageRequest.of(1, 20), 0);

    service.searchBands(NO_BAND_CONDITION, 2, 20);

    @SuppressWarnings("unchecked")
    ArgumentCaptor<Pageable> captor = ArgumentCaptor.forClass(Pageable.class);
    verify(bandRepository).findAll(any(Specification.class), captor.capture());
    assertThat(captor.getValue().getPageNumber()).isEqualTo(1);
    assertThat(captor.getValue().getPageSize()).isEqualTo(20);
    assertThat(captor.getValue().getSort())
        .isEqualTo(Sort.by(Sort.Order.desc("createdAt"), Sort.Order.desc("id")));
    verifyNoInteractions(bandGenreRepository);
  }
}
