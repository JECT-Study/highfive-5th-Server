package com.ject.highfive.concert.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import java.util.List;

// API 명세 1.10
public record LineupReorderRequest(
    @Schema(description = "지금 참여 중인 밴드 전부를 새 공연 순서대로. 주최 팀 포함", example = "[7, 3, 12]")
        @NotEmpty(message = "밴드 목록은 필수입니다.")
        List<@NotNull(message = "밴드 id가 비어 있습니다.") Long> bandIds) {}
