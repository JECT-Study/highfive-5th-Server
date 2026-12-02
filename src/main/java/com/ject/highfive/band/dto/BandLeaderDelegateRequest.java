package com.ject.highfive.band.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;

public record BandLeaderDelegateRequest(
    @Schema(description = "대표자를 넘겨받을 팀원의 회원 ID (밴드 프로필의 members[].userId)", example = "15")
        @NotNull(message = "위임할 팀원을 골라 주세요.")
        Long userId) {}
