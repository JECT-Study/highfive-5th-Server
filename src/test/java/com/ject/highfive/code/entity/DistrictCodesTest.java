package com.ject.highfive.code.entity;

import static org.assertj.core.api.Assertions.assertThat;

import com.ject.highfive.code.entity.DistrictCodes.District;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

// codes/districts.csv(국토교통부 법정동코드 2026-09-29의 기초자치단체 시·군·구)를 잘 읽는지 확인한다
class DistrictCodesTest {

  // 행정표준 시·도 코드 앞 2자리 (시·군·구 코드는 이것으로 시작한다)
  private static final Map<RegionCode, String> SIDO =
      Map.ofEntries(
          Map.entry(RegionCode.SEOUL, "11"),
          Map.entry(RegionCode.JEONNAM_GWANGJU, "12"),
          Map.entry(RegionCode.BUSAN, "26"),
          Map.entry(RegionCode.DAEGU, "27"),
          Map.entry(RegionCode.INCHEON, "28"),
          Map.entry(RegionCode.DAEJEON, "30"),
          Map.entry(RegionCode.ULSAN, "31"),
          Map.entry(RegionCode.SEJONG, "36"),
          Map.entry(RegionCode.GYEONGGI, "41"),
          Map.entry(RegionCode.CHUNGBUK, "43"),
          Map.entry(RegionCode.CHUNGNAM, "44"),
          Map.entry(RegionCode.GYEONGBUK, "47"),
          Map.entry(RegionCode.GYEONGNAM, "48"),
          Map.entry(RegionCode.JEJU, "50"),
          Map.entry(RegionCode.GANGWON, "51"),
          Map.entry(RegionCode.JEONBUK, "52"));

  private static List<District> all() {
    return Arrays.stream(RegionCode.values()).flatMap(r -> DistrictCodes.of(r).stream()).toList();
  }

  @Test
  @DisplayName("시·군·구 229개, 코드는 5자리 숫자이고 겹치지 않으며 시·도 코드로 시작한다")
  void loadsAllDistricts() {
    List<District> districts = all();

    assertThat(districts).hasSize(229);
    assertThat(districts).allMatch(d -> d.code().matches("\\d{5}") && !d.name().isBlank());
    assertThat(districts.stream().map(District::code).distinct()).hasSize(229);
    assertThat(districts).allMatch(d -> d.code().startsWith(SIDO.get(d.region())));
    assertThat(SIDO).hasSize(RegionCode.values().length);
  }

  @Test
  @DisplayName("세종만 시·군·구가 없고(ALL만), 나머지 시·도는 하나 이상 있다")
  void everyRegionButSejongHasDistricts() {
    Map<RegionCode, Integer> counts =
        Arrays.stream(RegionCode.values())
            .collect(Collectors.toMap(r -> r, r -> DistrictCodes.of(r).size()));

    assertThat(counts.get(RegionCode.SEJONG)).isZero();
    assertThat(counts.get(RegionCode.SEOUL)).isEqualTo(25);
    assertThat(counts.get(RegionCode.JEONNAM_GWANGJU)).isEqualTo(27);
    assertThat(counts.get(RegionCode.INCHEON)).isEqualTo(11);
    assertThat(counts.entrySet())
        .filteredOn(e -> e.getKey() != RegionCode.SEJONG)
        .allMatch(e -> e.getValue() > 0);
  }

  @Test
  @DisplayName("ALL은 어느 시·도에나 속하고, 구 코드는 자기 시·도에만 속한다")
  void belongsTo() {
    assertThat(DistrictCodes.belongsTo(RegionCode.SEJONG, DistrictCodes.ALL)).isTrue();
    assertThat(DistrictCodes.belongsTo(RegionCode.SEOUL, "11680")).isTrue();
    assertThat(DistrictCodes.belongsTo(RegionCode.BUSAN, "11680")).isFalse();
    assertThat(DistrictCodes.belongsTo(RegionCode.SEOUL, "99999")).isFalse();
    assertThat(DistrictCodes.regionsOf(List.of("11680", "26110", "99999", DistrictCodes.ALL)))
        .containsExactlyInAnyOrder(RegionCode.SEOUL, RegionCode.BUSAN);
  }
}
