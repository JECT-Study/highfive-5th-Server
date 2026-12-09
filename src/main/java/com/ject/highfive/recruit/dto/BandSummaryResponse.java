package com.ject.highfive.recruit.dto;

import com.ject.highfive.band.entity.Band;
import com.ject.highfive.band.entity.BandGenre;
import com.ject.highfive.band.entity.BandRegionDistrict;
import com.ject.highfive.code.entity.CareerLevel;
import com.ject.highfive.code.entity.DistrictCodes;
import com.ject.highfive.code.entity.GenreCode;
import com.ject.highfive.code.entity.RegionCode;
import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;

// 팀 탭 카드 필드는 명세 예시대로. Figma 팀 탭 확인 후 맞춘다(명세 [합의 필요])
public record BandSummaryResponse(
    Long bandId,
    String name,
    String profileImageUrl,
    List<GenreCode> genres,
    @Schema(description = "밴드 장르 기타(ETC)의 직접 입력 값. 없으면 null", nullable = true)
        String genreCustomName,
    @Schema(description = "밴드 연주 기간") CareerLevel careerLevel,
    @Schema(description = "밴드 활동 지역") ActivityRegion activityRegion,
    @Schema(description = "지금 합류한(ACTIVE) 팀원 수") int memberCount) {

  public static BandSummaryResponse from(
      Band band, List<BandGenre> genres, List<BandRegionDistrict> districts, int memberCount) {
    return new BandSummaryResponse(
        band.getId(),
        band.getName(),
        band.getProfileImageUrl(),
        BandGenre.codesOf(genres),
        BandGenre.customNameOf(genres),
        band.getCareerLevel(),
        ActivityRegion.of(band.getRegionCode(), districts),
        memberCount);
  }

  public record ActivityRegion(
      @Schema(description = "활동 지역 시·도") RegionCode sido,
      @Schema(description = "\"OO 전체\"(그 시·도 전체)면 true. 이때 sigungu는 빈 배열") boolean allSigungu,
      @Schema(description = "고른 시·군·구 코드 (고른 순서)") List<String> sigungu) {

    static ActivityRegion of(RegionCode sido, List<BandRegionDistrict> districts) {
      List<String> codes = districts.stream().map(BandRegionDistrict::getDistrictCode).toList();
      boolean all = codes.contains(DistrictCodes.ALL);
      return new ActivityRegion(sido, all, all ? List.of() : codes);
    }
  }
}
