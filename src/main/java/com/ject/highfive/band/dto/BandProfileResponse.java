package com.ject.highfive.band.dto;

import com.ject.highfive.band.entity.Band;
import com.ject.highfive.band.entity.BandGenre;
import com.ject.highfive.band.entity.BandMedia;
import com.ject.highfive.band.entity.BandMediaType;
import com.ject.highfive.band.entity.BandMember;
import com.ject.highfive.band.entity.BandPosition;
import com.ject.highfive.band.entity.BandRegionDistrict;
import com.ject.highfive.band.entity.BandRole;
import com.ject.highfive.band.entity.BandSnsLink;
import com.ject.highfive.code.entity.CareerLevel;
import com.ject.highfive.code.entity.RegionCode;
import com.ject.highfive.user.entity.User;
import com.ject.highfive.user.entity.UserPosition;
import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;
import java.util.Objects;

public record BandProfileResponse(
    Long bandId,
    String name,
    @Schema(description = "연주 장르 코드 목록") List<String> genreCodes,
    @Schema(description = "장르 \"기타\"(ETC) 직접 입력 값. ETC가 없으면 null", nullable = true)
        String genreCustomName,
    @Schema(description = "밴드 편성(연주 포지션) 코드 목록") List<String> positionCodes,
    @Schema(description = "포지션 \"직접입력\"(CUSTOM) 값. CUSTOM이 없으면 null", nullable = true)
        String positionCustomName,
    CareerLevel careerLevel,
    @Schema(description = "생성·수정 때 입력한 팀원 수 (실제 합류 인원과 별개)") int memberCount,
    @Schema(description = "활동 지역 시·도") RegionCode regionCode,
    @Schema(description = "활동 지역 시·군·구 코드 (고른 순서). \"OO 전체\"면 [\"ALL\"]")
        List<String> districtCodes,
    String introduction,
    @Schema(description = "밴드 대표 사진. 없으면 null", nullable = true) String profileImageUrl,
    @Schema(description = "SNS 링크 (표시 순서, 최대 5개). 없으면 빈 배열") List<String> snsLinks,
    @Schema(description = "사진 주소 (표시 순서). 없으면 빈 배열") List<String> photos,
    @Schema(description = "영상 링크 (표시 순서). 없으면 빈 배열") List<String> videos,
    @Schema(description = "지금 속한 팀원 (대표자 먼저, 그다음 합류한 순서)") List<Member> members,
    @Schema(description = "내가 이 밴드의 팀원인지. 내 밴드면 앱은 문의하기 버튼을 숨긴다 (결정 #97)") boolean isMyBand,
    @Schema(description = "이 밴드에서 내 역할. 팀원이 아니면 null", nullable = true) BandRole myRole,
    @Schema(description = "방 코드. 팀원에게만 주고 그 밖에는 null", nullable = true) String inviteCode) {

  public static BandProfileResponse of(
      Band band,
      List<BandGenre> genres,
      List<BandPosition> positions,
      List<BandRegionDistrict> districts,
      List<BandSnsLink> snsLinks,
      List<BandMedia> media,
      List<Member> members,
      BandMember myMembership) {
    boolean isMyBand = myMembership != null;
    return new BandProfileResponse(
        band.getId(),
        band.getName(),
        genres.stream().map(genre -> genre.getGenreCode().name()).toList(),
        customNameOf(genres.stream().map(BandGenre::getCustomName).toList()),
        positions.stream().map(position -> position.getPositionCode().name()).toList(),
        customNameOf(positions.stream().map(BandPosition::getCustomName).toList()),
        band.getCareerLevel(),
        band.getDeclaredMemberCount(),
        band.getRegionCode(),
        districts.stream().map(BandRegionDistrict::getDistrictCode).toList(),
        band.getIntroduction(),
        band.getProfileImageUrl(),
        snsLinks.stream().map(BandSnsLink::getUrl).toList(),
        urlsOf(media, BandMediaType.PHOTO),
        urlsOf(media, BandMediaType.VIDEO),
        members,
        isMyBand,
        isMyBand ? myMembership.getRole() : null,
        isMyBand ? band.getInviteCode() : null);
  }

  // 직접 입력 값은 ETC·CUSTOM 행 하나에만 있다
  private static String customNameOf(List<String> customNames) {
    return customNames.stream().filter(Objects::nonNull).findFirst().orElse(null);
  }

  private static List<String> urlsOf(List<BandMedia> media, BandMediaType type) {
    return media.stream()
        .filter(item -> item.getMediaType() == type)
        .map(BandMedia::getUrl)
        .toList();
  }

  // 팀원 포지션은 밴드별로 따로 두지 않고 개인 프로필 포지션을 보여 준다 (결정 #92)
  public record Member(
      Long userId,
      @Schema(description = "닉네임. 프로필을 만들기 전이면 null", nullable = true) String nickname,
      @Schema(description = "프로필 사진. 없으면 null", nullable = true) String profileImageUrl,
      BandRole role,
      @Schema(description = "개인 프로필의 연주 포지션 코드 목록") List<String> positionCodes,
      @Schema(description = "포지션 \"직접입력\"(CUSTOM) 값. 없으면 null", nullable = true)
          String positionCustomName) {

    public static Member of(BandMember membership, List<UserPosition> positions) {
      User user = membership.getUser();
      return new Member(
          user.getId(),
          user.getNickname(),
          user.getProfileImageUrl(),
          membership.getRole(),
          positions.stream().map(position -> position.getPositionCode().name()).toList(),
          customNameOf(positions.stream().map(UserPosition::getCustomName).toList()));
    }
  }
}
