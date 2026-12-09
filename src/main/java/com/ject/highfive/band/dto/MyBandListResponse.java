package com.ject.highfive.band.dto;

import com.ject.highfive.band.entity.Band;
import com.ject.highfive.band.entity.BandGenre;
import com.ject.highfive.band.entity.BandMember;
import com.ject.highfive.band.entity.BandRole;
import com.ject.highfive.code.entity.CustomNames;
import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;
import java.util.Map;

public record MyBandListResponse(
    @Schema(description = "내가 속한 밴드 (합류한 순서). 없으면 빈 배열") List<MyBand> bands) {

  public static MyBandListResponse of(
      List<BandMember> memberships,
      Map<Long, List<BandGenre>> genresByBandId,
      Map<Long, Integer> memberCounts) {
    return new MyBandListResponse(
        memberships.stream()
            .map(
                membership -> {
                  Long bandId = membership.getBand().getId();
                  return MyBand.of(
                      membership,
                      genresByBandId.getOrDefault(bandId, List.of()),
                      memberCounts.getOrDefault(bandId, 0));
                })
            .toList());
  }

  @Schema(name = "MyBandListResponseMyBand")
  public record MyBand(
      Long bandId,
      String name,
      @Schema(description = "밴드 대표 사진. 없으면 null (앱이 기본 이미지 표시)", nullable = true)
          String profileImageUrl,
      @Schema(description = "이 밴드에서 내 역할: LEADER(대표자) / MEMBER(팀원)") BandRole role,
      @Schema(description = "방 코드 (영문 대문자+숫자 4자리). 팀원 누구나 복사·공유할 수 있다") String inviteCode,
      @Schema(description = "연주 장르 코드 목록") List<String> genreCodes,
      @Schema(description = "장르 \"기타\"(ETC) 직접 입력 값. ETC가 없으면 null", nullable = true)
          String genreCustomName,
      @Schema(description = "지금 합류한(ACTIVE) 팀원 수") int memberCount) {

    public static MyBand of(BandMember membership, List<BandGenre> genres, int memberCount) {
      Band band = membership.getBand();
      return new MyBand(
          band.getId(),
          band.getName(),
          band.getProfileImageUrl(),
          membership.getRole(),
          band.getInviteCode(),
          genres.stream().map(genre -> genre.getGenreCode().name()).toList(),
          CustomNames.firstOf(genres.stream().map(BandGenre::getCustomName).toList()),
          memberCount);
    }
  }
}
