package com.ject.highfive.ticket.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;

// 티켓관리 탭 상단 바의 계좌 주인 (#44)
public record AccountOwnerResponse(
    Long userId,
    @Schema(description = "닉네임", nullable = true) String nickname,
    @Schema(description = "이 공연에 참여한 소속 밴드 이름. 두 팀에 속하면 둘 다") List<String> bandNames) {}
