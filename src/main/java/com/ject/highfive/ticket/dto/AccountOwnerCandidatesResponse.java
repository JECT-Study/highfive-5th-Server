package com.ject.highfive.ticket.dto;

import com.ject.highfive.band.entity.BandRole;
import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;

// 계좌 주인 변경 시트 (#44). 밴드 칩마다 그 밴드 팀원을 보여 준다
public record AccountOwnerCandidatesResponse(
    Long currentOwnerUserId, @Schema(description = "참여 팀. 공연 순서대로") List<BandEntry> bands) {

  public record BandEntry(
      Long bandId,
      String name,
      @Schema(description = "밴드 칩 인원 수. 두 팀에 속한 사람도 양쪽에서 센다") int memberCount,
      @Schema(description = "대표자 먼저, 그다음 합류한 순서") List<Member> members) {}

  @Schema(name = "AccountOwnerCandidatesResponseMember")
  public record Member(
      Long userId,
      @Schema(nullable = true) String nickname,
      @Schema(nullable = true) String profileImageUrl,
      BandRole role,
      @Schema(description = "개인 프로필의 연주 포지션 코드") List<String> positionCodes,
      @Schema(description = "포지션 직접입력(CUSTOM) 값", nullable = true) String positionCustomName,
      @Schema(description = "\"현재 계좌 주인\" 태그") boolean currentOwner,
      @Schema(description = "이 공연에 참여한 다른 소속 밴드. 비어 있지 않으면 \"2팀\" 태그")
          List<String> otherBandNames) {}
}
