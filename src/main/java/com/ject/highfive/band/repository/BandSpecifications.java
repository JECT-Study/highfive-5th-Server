package com.ject.highfive.band.repository;

import com.ject.highfive.band.entity.Band;
import com.ject.highfive.band.entity.BandGenre;
import com.ject.highfive.band.entity.BandRegionDistrict;
import com.ject.highfive.band.entity.BandStatus;
import com.ject.highfive.code.entity.CareerLevel;
import com.ject.highfive.code.entity.DistrictCodes;
import com.ject.highfive.code.entity.GenreCode;
import com.ject.highfive.code.entity.RegionCode;
import com.ject.highfive.recruit.entity.WantedCareerLevel;
import jakarta.persistence.criteria.Root;
import jakarta.persistence.criteria.Subquery;
import java.util.Arrays;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Stream;
import org.springframework.data.jpa.domain.Specification;

// 팀 검색(2.6) 조건. 값이 없으면 null을 돌려 조건을 건너뛴다
public final class BandSpecifications {

  // MySQL 문자열에서 \는 그 자체가 이스케이프라 쓰지 않는다
  private static final char LIKE_ESCAPE = '!';

  private BandSpecifications() {}

  public static Specification<Band> search(
      String keyword,
      String region,
      Collection<GenreCode> genres,
      Collection<WantedCareerLevel> careerLevels) {
    return search(keyword, region, null, genres, careerLevels);
  }

  public static Specification<Band> search(
      String keyword,
      String region,
      Collection<String> districts,
      Collection<GenreCode> genres,
      Collection<WantedCareerLevel> careerLevels) {
    return Stream.of(
            active(),
            nameContains(keyword),
            regionEq(region),
            districtIn(districts),
            genreIn(genres),
            careerLevelIn(careerLevels))
        .filter(Objects::nonNull)
        .reduce(Specification::and)
        .orElseThrow();
  }

  static Specification<Band> active() {
    return (root, query, cb) -> cb.equal(root.get("status"), BandStatus.ACTIVE);
  }

  // 이름 컬럼이 utf8mb4_bin(대소문자 구분)이라 양쪽을 소문자로 바꿔 비교한다
  static Specification<Band> nameContains(String keyword) {
    if (keyword == null || keyword.isBlank()) {
      return null;
    }
    String pattern = "%" + escapeLike(keyword.strip().toLowerCase(Locale.ROOT)) + "%";
    return (root, query, cb) -> cb.like(cb.lower(root.get("name")), pattern, LIKE_ESCAPE);
  }

  // 명세(2.6)가 공고 검색(2.5)과 같이 목록에 없는 코드를 오류 대신 빈 결과로 정했다
  static Specification<Band> regionEq(String region) {
    if (region == null || region.isBlank()) {
      return null;
    }
    boolean known = Arrays.stream(RegionCode.values()).map(Enum::name).anyMatch(region::equals);
    if (!known) {
      return (root, query, cb) -> cb.disjunction();
    }
    return (root, query, cb) -> cb.equal(root.get("regionCode"), RegionCode.valueOf(region));
  }

  // 활동 지역의 시·군·구 (결정 BE-DEC-94·BE-DEC-102): 고른 구 중 하나라도 맞거나, 그 구들의 시·도 전체(ALL)인 밴드.
  // ALL을 보내면 시·군·구로 거르지 않는다(시·도는 regionEq가 거른다). 목록에 없는 코드는 아무것도 맞지 않는다.
  // 빈 값(?district=%20 등)은 region·keyword처럼 조건이 없는 것으로 본다
  static Specification<Band> districtIn(Collection<String> rawDistricts) {
    List<String> districts =
        rawDistricts == null
            ? List.of()
            : rawDistricts.stream()
                .filter(code -> code != null && !code.isBlank())
                .map(String::strip)
                .toList();
    if (districts.isEmpty() || districts.contains(DistrictCodes.ALL)) {
      return null;
    }
    Set<RegionCode> regions = DistrictCodes.regionsOf(districts);
    return (root, query, cb) -> {
      Subquery<Long> picked = query.subquery(Long.class);
      Root<BandRegionDistrict> district = picked.from(BandRegionDistrict.class);
      picked
          .select(district.get("id"))
          .where(cb.equal(district.get("band"), root), district.get("districtCode").in(districts));
      if (regions.isEmpty()) {
        return cb.exists(picked);
      }
      Subquery<Long> wholeRegion = query.subquery(Long.class);
      Root<BandRegionDistrict> all = wholeRegion.from(BandRegionDistrict.class);
      wholeRegion
          .select(all.get("id"))
          .where(
              cb.equal(all.get("band"), root),
              cb.equal(all.get("districtCode"), DistrictCodes.ALL));
      return cb.or(
          cb.exists(picked), cb.and(root.get("regionCode").in(regions), cb.exists(wholeRegion)));
    };
  }

  // join하면 밴드가 장르 수만큼 중복되어 페이징이 깨지므로 EXISTS로 거른다
  static Specification<Band> genreIn(Collection<GenreCode> genres) {
    if (genres == null || genres.isEmpty()) {
      return null;
    }
    return (root, query, cb) -> {
      Subquery<Long> sub = query.subquery(Long.class);
      Root<BandGenre> genre = sub.from(BandGenre.class);
      sub.select(genre.get("id"))
          .where(cb.equal(genre.get("band"), root), genre.get("genreCode").in(genres));
      return cb.exists(sub);
    };
  }

  // 공고 탭과 같은 필터를 보낼 수 있어 ANY(무관)가 오면 연주 기간으로 거르지 않는다
  static Specification<Band> careerLevelIn(Collection<WantedCareerLevel> careerLevels) {
    if (careerLevels == null
        || careerLevels.isEmpty()
        || careerLevels.contains(WantedCareerLevel.ANY)) {
      return null;
    }
    List<CareerLevel> levels =
        careerLevels.stream().map(level -> CareerLevel.valueOf(level.name())).toList();
    return (root, query, cb) -> root.get("careerLevel").in(levels);
  }

  private static String escapeLike(String value) {
    return value
        .replace(String.valueOf(LIKE_ESCAPE), "" + LIKE_ESCAPE + LIKE_ESCAPE)
        .replace("%", LIKE_ESCAPE + "%")
        .replace("_", LIKE_ESCAPE + "_");
  }
}
