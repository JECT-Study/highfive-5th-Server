package com.ject.highfive.band.dto;

import com.ject.highfive.band.entity.Band;
import com.ject.highfive.band.entity.BandMember;
import com.ject.highfive.band.entity.BandRole;
import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;

public record MyBandListResponse(
    @Schema(description = "내가 속한 밴드 (합류한 순서). 없으면 빈 배열") List<MyBand> bands) {

  public static MyBandListResponse from(List<BandMember> memberships) {
    return new MyBandListResponse(memberships.stream().map(MyBand::from).toList());
  }

  public record MyBand(
      Long bandId,
      String name,
      @Schema(description = "밴드 대표 사진. 없으면 null (앱이 기본 이미지 표시)", nullable = true)
          String profileImageUrl,
      @Schema(description = "이 밴드에서 내 역할: LEADER(대표자) / MEMBER(팀원)") BandRole role,
      @Schema(description = "방 코드 (영문 대문자+숫자 4자리). 팀원 누구나 복사·공유할 수 있다") String inviteCode) {

    public static MyBand from(BandMember membership) {
      Band band = membership.getBand();
      return new MyBand(
          band.getId(),
          band.getName(),
          band.getProfileImageUrl(),
          membership.getRole(),
          band.getInviteCode());
    }
  }
}
