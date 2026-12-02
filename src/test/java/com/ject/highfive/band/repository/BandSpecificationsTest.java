package com.ject.highfive.band.repository;

import static org.assertj.core.api.Assertions.assertThat;

import com.ject.highfive.band.entity.Band;
import com.ject.highfive.band.entity.BandGenre;
import com.ject.highfive.band.entity.BandRegionDistrict;
import com.ject.highfive.code.entity.CareerLevel;
import com.ject.highfive.code.entity.DistrictCodes;
import com.ject.highfive.code.entity.GenreCode;
import com.ject.highfive.code.entity.RegionCode;
import com.ject.highfive.recruit.entity.WantedCareerLevel;
import com.ject.highfive.support.BandFixture;
import com.ject.highfive.support.MySqlRepositoryTest;
import jakarta.persistence.EntityManager;
import java.util.Collection;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;

// 팀 검색(2.6) 조건을 실제 MySQL에서 확인한다. 이름 컬럼이 utf8mb4_bin이라 대소문자 무시가 쿼리에 달려 있다
@MySqlRepositoryTest
class BandSpecificationsTest {

  private static final Sort LATEST = Sort.by(Sort.Order.desc("createdAt"), Sort.Order.desc("id"));

  @Autowired BandRepository bandRepository;
  @Autowired BandGenreRepository bandGenreRepository;
  @Autowired BandRegionDistrictRepository bandRegionDistrictRepository;
  @Autowired EntityManager entityManager;

  private Band dawn;
  private Band sunset;
  private Band factory;
  private Band blueNote;

  @BeforeEach
  void setUp() {
    dawn = saved("새벽세시", RegionCode.SEOUL, CareerLevel.Y1_TO_3, GenreCode.ROCK, GenreCode.INDIE);
    sunset = saved("노을", RegionCode.SEOUL, CareerLevel.UNDER_1Y, GenreCode.POP);
    factory = saved("소음공장", RegionCode.GYEONGGI, CareerLevel.OVER_3Y, GenreCode.ROCK);
    blueNote = saved("TheBlue", RegionCode.BUSAN, CareerLevel.UNDER_1Y, GenreCode.JAZZ);
  }

  private Band saved(String name, RegionCode region, CareerLevel careerLevel, GenreCode... genres) {
    Band band = bandRepository.saveAndFlush(BandFixture.band(name, region, careerLevel));
    for (GenreCode genre : genres) {
      bandGenreRepository.saveAndFlush(new BandGenre(band, genre, null));
    }
    return band;
  }

  private Page<Band> search(
      String keyword,
      String region,
      Collection<GenreCode> genres,
      Collection<WantedCareerLevel> careerLevels,
      PageRequest pageRequest) {
    return bandRepository.findAll(
        BandSpecifications.search(keyword, region, genres, careerLevels), pageRequest);
  }

  private List<Long> ids(
      String keyword,
      String region,
      Collection<GenreCode> genres,
      Collection<WantedCareerLevel> careerLevels) {
    return search(keyword, region, genres, careerLevels, PageRequest.of(0, 10, LATEST))
        .map(Band::getId)
        .getContent();
  }

  @Test
  @DisplayName("조건이 없으면 전부 최신순")
  void noConditionReturnsAllLatestFirst() {
    assertThat(ids(null, null, null, null))
        .containsExactly(blueNote.getId(), factory.getId(), sunset.getId(), dawn.getId());
    assertThat(ids("  ", "", List.of(), List.of()))
        .containsExactly(blueNote.getId(), factory.getId(), sunset.getId(), dawn.getId());
  }

  @Test
  @DisplayName("키워드는 이름 일부로 찾고, 앞뒤 공백과 대소문자를 무시한다")
  void keywordPartialIgnoringCaseAndSpaces() {
    assertThat(ids("  세시 ", null, null, null)).containsExactly(dawn.getId());
    assertThat(ids("BLUE", null, null, null)).containsExactly(blueNote.getId());
    assertThat(ids("theb", null, null, null)).containsExactly(blueNote.getId());
    assertThat(ids("없는밴드", null, null, null)).isEmpty();
  }

  @Test
  @DisplayName("키워드의 %와 _는 글자 그대로 찾는다")
  void keywordEscapesLikeWildcards() {
    assertThat(ids("%", null, null, null)).isEmpty();
    assertThat(ids("_", null, null, null)).isEmpty();
  }

  @Test
  @DisplayName("지역은 같은 밴드만, 목록에 없는 지역 코드면 빈 결과")
  void regionFilter() {
    assertThat(ids(null, "SEOUL", null, null)).containsExactly(sunset.getId(), dawn.getId());
    assertThat(ids(null, "MARS", null, null)).isEmpty();
    assertThat(ids(null, "seoul", null, null)).isEmpty();
  }

  @Test
  @DisplayName("시·군·구는 고른 구 중 하나라도 맞거나 그 시·도 전체(ALL)인 밴드만, ALL을 보내면 조건 없음 (결정 BE-DEC-94·102)")
  void districtFilter() {
    districts(dawn, "11440"); // 서울 마포구
    districts(sunset, DistrictCodes.ALL); // 서울 전체
    districts(factory, "41110"); // 경기 수원시
    districts(blueNote, DistrictCodes.ALL); // 부산 전체

    assertThat(districtIds(List.of("11440"))).containsExactly(sunset.getId(), dawn.getId());
    assertThat(districtIds(List.of("11680"))).containsExactly(sunset.getId());
    assertThat(districtIds(List.of("41110", "11440")))
        .containsExactly(factory.getId(), sunset.getId(), dawn.getId());
    assertThat(districtIds(List.of("99999"))).isEmpty();
    // 빈 값은 region·keyword처럼 조건 없음
    assertThat(districtIds(List.of(" "))).hasSize(4);
    assertThat(districtIds(List.of(DistrictCodes.ALL))).hasSize(4);
  }

  private void districts(Band band, String... codes) {
    for (String code : codes) {
      bandRegionDistrictRepository.saveAndFlush(new BandRegionDistrict(band, code));
    }
  }

  private List<Long> districtIds(List<String> districts) {
    return bandRepository
        .findAll(
            BandSpecifications.search(null, null, districts, null, null),
            PageRequest.of(0, 10, LATEST))
        .map(Band::getId)
        .getContent();
  }

  @Test
  @DisplayName("장르는 밴드 장르 중 하나라도 맞으면 한 번만 포함한다")
  void genreAnyMatchWithoutDuplicates() {
    assertThat(ids(null, null, List.of(GenreCode.ROCK, GenreCode.INDIE), null))
        .containsExactly(factory.getId(), dawn.getId());
  }

  @Test
  @DisplayName("연주 기간은 목록에 있는 밴드만, ANY가 하나라도 있으면 조건 없음")
  void careerLevelFilter() {
    assertThat(ids(null, null, null, List.of(WantedCareerLevel.UNDER_1Y)))
        .containsExactly(blueNote.getId(), sunset.getId());
    assertThat(ids(null, null, null, List.of(WantedCareerLevel.ANY, WantedCareerLevel.OVER_3Y)))
        .hasSize(4);
  }

  @Test
  @DisplayName("조건은 모두 AND로 묶인다")
  void conditionsAreAnded() {
    assertThat(ids("새벽", "SEOUL", List.of(GenreCode.ROCK), List.of(WantedCareerLevel.Y1_TO_3)))
        .containsExactly(dawn.getId());
    assertThat(ids("새벽", "BUSAN", null, null)).isEmpty();
  }

  @Test
  @DisplayName("삭제된 밴드는 찾지 않는다")
  void deletedBandExcluded() {
    // 밴드 삭제 API가 아직 없어 상태를 직접 바꾼다
    entityManager
        .createNativeQuery("update bands set status = 'DELETED' where id = :bandId")
        .setParameter("bandId", dawn.getId())
        .executeUpdate();

    assertThat(ids("새벽", null, null, null)).isEmpty();
  }

  @Test
  @DisplayName("장르로 걸러도 전체 개수는 밴드 수 기준이다")
  void paginationCountsBandsNotGenres() {
    Page<Band> page =
        search(
            null,
            null,
            List.of(GenreCode.ROCK, GenreCode.INDIE),
            null,
            PageRequest.of(0, 1, LATEST));

    assertThat(page.map(Band::getId).getContent()).containsExactly(factory.getId());
    assertThat(page.getTotalElements()).isEqualTo(2);
    assertThat(page.hasNext()).isTrue();
  }
}
