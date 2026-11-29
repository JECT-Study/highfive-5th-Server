package com.ject.highfive.chat.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;

public record InquiryCreateRequest(
    @Schema(description = "문의할 공고 ID", example = "1") @NotNull(message = "공고 ID는 필수입니다.")
        Long recruitPostId,
    @Schema(description = "문의하는 밴드 ID (내가 대표자인 밴드)", example = "2")
        @NotNull(message = "밴드 ID는 필수입니다.")
        Long bandId) {}
