package com.ject.highfive.code.entity;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

// 밴드 활동 지역의 시·군·구 목록 (결정 BE-DEC-94, JECT-275).
// 코드는 행정표준 시·군·구 5자리이고 기초자치단체 단위다(수원시 장안구 같은 일반구는 수원시로 묶는다).
// 목록이 230개라 enum 대신 codes/districts.csv에 두고 처음 쓸 때 한 번 읽는다
public final class DistrictCodes {

  // "OO 전체": 그 시·도 전체. 다른 구와 함께 고를 수 없다
  public static final String ALL = "ALL";

  private static final String RESOURCE = "/codes/districts.csv";

  private static final Map<RegionCode, List<District>> BY_REGION;
  private static final Map<String, District> BY_CODE;

  static {
    Map<RegionCode, List<District>> byRegion = new EnumMap<>(RegionCode.class);
    for (RegionCode region : RegionCode.values()) {
      byRegion.put(region, new ArrayList<>());
    }
    Map<String, District> byCode = new HashMap<>();
    for (District district : load()) {
      byRegion.get(district.region()).add(district);
      if (byCode.put(district.code(), district) != null) {
        throw new IllegalStateException("시·군·구 목록에 겹치는 코드가 있습니다: " + district.code());
      }
    }
    byRegion.replaceAll((region, districts) -> List.copyOf(districts));
    BY_REGION = Collections.unmodifiableMap(byRegion);
    BY_CODE = Map.copyOf(byCode);
  }

  private DistrictCodes() {}

  public record District(String code, RegionCode region, String name) {}

  // 시·도의 시·군·구 (파일 순서 = 코드 순서). 세종처럼 시·군·구가 없으면 빈 목록
  public static List<District> of(RegionCode region) {
    return BY_REGION.get(region);
  }

  public static Optional<District> find(String code) {
    return Optional.ofNullable(BY_CODE.get(code));
  }

  // 그 시·도에서 고를 수 있는 값인지 (ALL 포함)
  public static boolean belongsTo(RegionCode region, String code) {
    return ALL.equals(code)
        || find(code).map(district -> district.region() == region).orElse(false);
  }

  // 구 코드들이 속한 시·도 (없는 코드·ALL은 건너뛴다). 팀 검색에서 "OO 전체" 밴드를 함께 찾을 때 쓴다
  public static Set<RegionCode> regionsOf(Collection<String> codes) {
    return codes.stream()
        .filter(Objects::nonNull)
        .map(BY_CODE::get)
        .filter(Objects::nonNull)
        .map(District::region)
        .collect(Collectors.toUnmodifiableSet());
  }

  private static List<District> load() {
    InputStream in = DistrictCodes.class.getResourceAsStream(RESOURCE);
    if (in == null) {
      throw new IllegalStateException("시·군·구 목록 파일이 없습니다: " + RESOURCE);
    }
    try (BufferedReader reader =
        new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8))) {
      return reader
          .lines()
          .map(String::strip)
          .filter(line -> !line.isEmpty() && !line.startsWith("#"))
          .map(DistrictCodes::parse)
          .toList();
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
  }

  private static District parse(String line) {
    String[] columns = line.split(",", -1);
    if (columns.length != 3) {
      throw new IllegalStateException("시·군·구 목록 형식이 잘못되었습니다: " + line);
    }
    return new District(columns[0], RegionCode.valueOf(columns[1]), columns[2]);
  }
}
