package com.ject.highfive.chat.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;

public record BandInquiryCreateRequest(
    @Schema(description = "문의할 밴드 ID (프로필 주인 밴드)", example = "5")
        @NotNull(message = "문의할 밴드 ID는 필수입니다.")
        Long targetBandId,
    @Schema(description = "문의하는 밴드 ID (내가 대표자인 밴드)", example = "2")
        @NotNull(message = "밴드 ID는 필수입니다.")
        Long bandId) {}
