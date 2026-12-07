package com.ject.highfive.recruit.dto;

import com.ject.highfive.band.entity.Band;
import com.ject.highfive.band.entity.BandGenre;
import com.ject.highfive.code.entity.CareerLevel;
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
    @Schema(description = "밴드 지역 코드") RegionCode region,
    @Schema(description = "지금 합류한(ACTIVE) 팀원 수") int memberCount) {

  public static BandSummaryResponse from(Band band, List<BandGenre> genres, int memberCount) {
    return new BandSummaryResponse(
        band.getId(),
        band.getName(),
        band.getProfileImageUrl(),
        BandGenre.codesOf(genres),
        BandGenre.customNameOf(genres),
        band.getCareerLevel(),
        band.getRegionCode(),
        memberCount);
  }
}
