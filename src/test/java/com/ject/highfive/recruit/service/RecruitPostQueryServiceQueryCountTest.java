package com.ject.highfive.recruit.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.ject.highfive.band.entity.Band;
import com.ject.highfive.band.entity.BandGenre;
import com.ject.highfive.band.entity.BandRegionDistrict;
import com.ject.highfive.band.repository.BandGenreRepository;
import com.ject.highfive.band.repository.BandRegionDistrictRepository;
import com.ject.highfive.band.repository.BandRepository;
import com.ject.highfive.code.entity.GenreCode;
import com.ject.highfive.concert.entity.Concert;
import com.ject.highfive.concert.entity.ConcertTeam;
import com.ject.highfive.concert.entity.Genre;
import com.ject.highfive.concert.repository.ConcertRepository;
import com.ject.highfive.concert.repository.ConcertTeamRepository;
import com.ject.highfive.global.common.response.PageResponse;
import com.ject.highfive.recruit.dto.BandSearchRequest;
import com.ject.highfive.recruit.dto.BandSummaryResponse;
import com.ject.highfive.recruit.dto.RecruitPostSearchRequest;
import com.ject.highfive.recruit.dto.RecruitPostSummaryResponse;
import com.ject.highfive.recruit.entity.RecruitPost;
import com.ject.highfive.recruit.entity.RecruitPostFavorite;
import com.ject.highfive.recruit.repository.RecruitPostFavoriteRepository;
import com.ject.highfive.recruit.repository.RecruitPostRepository;
import com.ject.highfive.support.BandFixture;
import com.ject.highfive.support.MySqlIntegrationTest;
import com.ject.highfive.support.RecruitPostFixture;
import jakarta.persistence.EntityManagerFactory;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import org.hibernate.SessionFactory;
import org.hibernate.stat.Statistics;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

// 공고 수가 늘어도 쿼리 수가 늘지 않는지(N+1 없음) 실제 MySQL에서 센다 (스펙 4.5).
// Hibernate 통계는 컨텍스트 프로퍼티 대신 측정 구간에서만 동적으로 켜 컨텍스트를 공유한다
@MySqlIntegrationTest
class RecruitPostQueryServiceQueryCountTest {

  private static final Long USER_ID = 7L;
  private static final RecruitPostSearchRequest NO_CONDITION =
      new RecruitPostSearchRequest(null, null, null, null, false);

  @Autowired RecruitPostQueryService queryService;
  @Autowired RecruitPostRepository recruitPostRepository;
  @Autowired RecruitPostFavoriteRepository favoriteRepository;
  @Autowired ConcertRepository concertRepository;
  @Autowired ConcertTeamRepository concertTeamRepository;
  @Autowired BandRepository bandRepository;
  @Autowired BandGenreRepository bandGenreRepository;
  @Autowired BandRegionDistrictRepository bandRegionDistrictRepository;
  @Autowired EntityManagerFactory entityManagerFactory;

  private final List<Band> createdBands = new ArrayList<>();

  @AfterEach
  void cleanUp() {
    favoriteRepository.deleteAll();
    recruitPostRepository.deleteAll();
    concertTeamRepository.deleteAll();
    concertRepository.deleteAll();
    if (!createdBands.isEmpty()) {
      bandRegionDistrictRepository.deleteAll(
          bandRegionDistrictRepository.findAllByBandIdInOrderByIdAsc(
              createdBands.stream().map(Band::getId).toList()));
      bandGenreRepository.deleteAll(
          bandGenreRepository.findAllByBandIdInOrderByIdAsc(
              createdBands.stream().map(Band::getId).toList()));
      bandRepository.deleteAll(createdBands);
      createdBands.clear();
    }
  }

  private void savePosts(int count) {
    Band hostBand = bandRepository.saveAndFlush(BandFixture.band());
    createdBands.add(hostBand);
    for (int i = 0; i < count; i++) {
      Band guestBand = bandRepository.saveAndFlush(BandFixture.band());
      createdBands.add(guestBand);
      Concert concert =
          concertRepository.saveAndFlush(
              Concert.builder()
                  .hostBandId(hostBand.getId())
                  .createdBy(1L)
                  .title("공연" + i)
                  .recruitTeamCount(3)
                  .performDate(LocalDate.of(2999, 12, 20))
                  .region("SEOUL")
                  .genres(List.of(Genre.ROCK, Genre.INDIE))
                  .build());
      concertTeamRepository.saveAndFlush(
          ConcertTeam.builder().concert(concert).bandId(hostBand.getId()).build());
      concertTeamRepository.saveAndFlush(
          ConcertTeam.builder().concert(concert).bandId(guestBand.getId()).build());
      RecruitPost post =
          recruitPostRepository.saveAndFlush(RecruitPostFixture.recruitPost(concert));
      favoriteRepository.saveAndFlush(
          RecruitPostFavorite.builder().userId(USER_ID).recruitPost(post).build());
    }
  }

  private long statementsFor(int size) {
    Statistics statistics = entityManagerFactory.unwrap(SessionFactory.class).getStatistics();
    boolean previouslyEnabled = statistics.isStatisticsEnabled();
    statistics.setStatisticsEnabled(true);
    statistics.clear();
    try {
      PageResponse<RecruitPostSummaryResponse> result =
          queryService.search(NO_CONDITION, 1, size, USER_ID);
      assertThat(result.content()).hasSize(size);
      assertThat(result.content())
          .allSatisfy(
              summary -> {
                assertThat(summary.genres()).containsExactly(Genre.ROCK, Genre.INDIE);
                assertThat(summary.joinedTeamCount()).isEqualTo(1);
                assertThat(summary.isFavorite()).isTrue();
              });
      return statistics.getPrepareStatementCount();
    } finally {
      statistics.setStatisticsEnabled(previouslyEnabled);
    }
  }

  @Test
  @DisplayName("공고 2개를 읽을 때와 8개를 읽을 때 쿼리 수가 같고 6번이다")
  void statementCountDoesNotGrowWithPageSize() {
    savePosts(10);

    long small = statementsFor(2);
    long large = statementsFor(8);

    // 공고+공연, 개수, 장르, 합류 팀 수, 찜, 내가 대표자인 밴드 (결과가 size만큼 차서 개수 쿼리도 나간다)
    assertThat(small).isEqualTo(6);
    assertThat(large).isEqualTo(small);
  }

  private long favoriteStatementsFor(int size) {
    Statistics statistics = entityManagerFactory.unwrap(SessionFactory.class).getStatistics();
    boolean previouslyEnabled = statistics.isStatisticsEnabled();
    statistics.setStatisticsEnabled(true);
    statistics.clear();
    try {
      PageResponse<RecruitPostSummaryResponse> result =
          queryService.getMyFavorites(USER_ID, 1, size);
      assertThat(result.content()).hasSize(size);
      assertThat(result.content())
          .allSatisfy(
              summary -> {
                assertThat(summary.genres()).containsExactly(Genre.ROCK, Genre.INDIE);
                assertThat(summary.joinedTeamCount()).isEqualTo(1);
                assertThat(summary.isFavorite()).isTrue();
              });
      return statistics.getPrepareStatementCount();
    } finally {
      statistics.setStatisticsEnabled(previouslyEnabled);
    }
  }

  @Test
  @DisplayName("내 찜 목록은 공고 2개를 읽을 때와 8개를 읽을 때 쿼리 수가 같고 5번이다")
  void favoriteStatementCountDoesNotGrowWithPageSize() {
    savePosts(10);

    long small = favoriteStatementsFor(2);
    long large = favoriteStatementsFor(8);

    // 찜+공고+공연, 개수, 장르, 합류 팀 수, 내가 대표자인 밴드 (결과가 size만큼 차서 개수 쿼리도 나간다)
    assertThat(small).isEqualTo(5);
    assertThat(large).isEqualTo(small);
  }

  @Test
  @DisplayName("상세는 로그인한 비멤버 기준 쿼리 11번이다: 주최 대표자·팀원 확인 2번 포함 (JECT-302)")
  void detailStatementCount() {
    savePosts(1);
    Long postId = recruitPostRepository.findAll().get(0).getId();
    Statistics statistics = entityManagerFactory.unwrap(SessionFactory.class).getStatistics();
    boolean previouslyEnabled = statistics.isStatisticsEnabled();
    statistics.setStatisticsEnabled(true);
    statistics.clear();
    try {
      queryService.getDetail(postId, USER_ID);
      // 공고+공연, 팀 유형, 공연 장르, 참여 팀, 밴드, 밴드 장르, 팀원 수, 셋리스트, 찜,
      // 주최 대표자 확인, 주최 팀원 확인
      assertThat(statistics.getPrepareStatementCount()).isEqualTo(11);
    } finally {
      statistics.setStatisticsEnabled(previouslyEnabled);
    }
  }

  // 같은 컨테이너의 다른 테스트가 만든 밴드와 섞이지 않게 이름 검색어로 이 테스트의 밴드만 찾는다
  private static final String BAND_KEYWORD = "쿼리수";

  private void saveBands(int count) {
    for (int i = 0; i < count; i++) {
      Band band = bandRepository.saveAndFlush(BandFixture.band(BAND_KEYWORD + i));
      createdBands.add(band);
      bandGenreRepository.saveAndFlush(new BandGenre(band, GenreCode.ROCK, null));
      bandGenreRepository.saveAndFlush(new BandGenre(band, GenreCode.INDIE, null));
      bandRegionDistrictRepository.saveAndFlush(new BandRegionDistrict(band, "11440"));
      bandRegionDistrictRepository.saveAndFlush(new BandRegionDistrict(band, "11500"));
    }
  }

  private long bandSearchStatementsFor(int size) {
    Statistics statistics = entityManagerFactory.unwrap(SessionFactory.class).getStatistics();
    boolean previouslyEnabled = statistics.isStatisticsEnabled();
    statistics.setStatisticsEnabled(true);
    statistics.clear();
    try {
      PageResponse<BandSummaryResponse> result =
          queryService.searchBands(new BandSearchRequest(BAND_KEYWORD, null, null, null), 1, size);
      assertThat(result.content()).hasSize(size);
      assertThat(result.content())
          .allSatisfy(
              band -> {
                assertThat(band.genres()).containsExactly(GenreCode.ROCK, GenreCode.INDIE);
                assertThat(band.activityRegion().sigungu()).containsExactly("11440", "11500");
              });
      return statistics.getPrepareStatementCount();
    } finally {
      statistics.setStatisticsEnabled(previouslyEnabled);
    }
  }

  @Test
  @DisplayName("팀 검색은 밴드 2개를 읽을 때와 8개를 읽을 때 쿼리 수가 같고 5번이다")
  void bandSearchStatementCountDoesNotGrowWithPageSize() {
    saveBands(10);

    long small = bandSearchStatementsFor(2);
    long large = bandSearchStatementsFor(8);

    // 밴드, 개수, 밴드 장르, 활동 지역, 팀원 수
    assertThat(small).isEqualTo(5);
    assertThat(large).isEqualTo(small);
  }
}
