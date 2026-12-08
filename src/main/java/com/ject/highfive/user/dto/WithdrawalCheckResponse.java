package com.ject.highfive.user.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;

public record WithdrawalCheckResponse(
    @Schema(description = "지금 탈퇴할 수 있는지. blockers가 비어 있으면 true") boolean withdrawable,
    @Schema(description = "탈퇴를 막는 항목. 없으면 빈 배열") List<Blocker> blockers,
    @Schema(description = "탈퇴하면 함께 삭제되는 밴드(다른 팀원이 없는 내 밴드). 없으면 빈 배열")
        List<BandToDelete> bandsToDelete) {

  public static WithdrawalCheckResponse of(List<Blocker> blockers, List<BandToDelete> bands) {
    return new WithdrawalCheckResponse(blockers.isEmpty(), blockers, bands);
  }

  public record Blocker(
      WithdrawalBlockType type,
      Long bandId,
      String bandName,
      @Schema(description = "이 밴드의 현재 팀원 수 (대표자 포함). LEADER_HAS_MEMBERS는 2 이상, 혼자인 밴드는 1")
          int memberCount,
      @Schema(description = "LEADER_HAS_MEMBERS면 null", nullable = true) Long concertId,
      @Schema(description = "LEADER_HAS_MEMBERS면 null", nullable = true) String concertTitle) {}

  public record BandToDelete(Long bandId, String bandName) {}
}
