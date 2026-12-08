package com.ject.highfive.band.dto;

import com.ject.highfive.band.entity.Band;
import com.ject.highfive.band.entity.BandGenre;
import com.ject.highfive.code.entity.CareerLevel;
import com.ject.highfive.code.entity.CustomNames;
import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;

public record BandPreviewResponse(
    Long bandId,
    String name,
    @Schema(description = "밴드 대표 사진. 없으면 null", nullable = true) String profileImageUrl,
    @Schema(description = "대표자 닉네임. 프로필을 만들기 전이면 null", nullable = true) String leaderNickname,
    @Schema(description = "연주 장르 코드 목록") List<String> genreCodes,
    @Schema(description = "장르 \"기타\"(ETC) 직접 입력 값. ETC가 없으면 null", nullable = true)
        String genreCustomName,
    CareerLevel careerLevel,
    String introduction) {

  public static BandPreviewResponse of(Band band, String leaderNickname, List<BandGenre> genres) {
    return new BandPreviewResponse(
        band.getId(),
        band.getName(),
        band.getProfileImageUrl(),
        leaderNickname,
        genres.stream().map(genre -> genre.getGenreCode().name()).toList(),
        CustomNames.firstOf(genres.stream().map(BandGenre::getCustomName).toList()),
        band.getCareerLevel(),
        band.getIntroduction());
  }
}
