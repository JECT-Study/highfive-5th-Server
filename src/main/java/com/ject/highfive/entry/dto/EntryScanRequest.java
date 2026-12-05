package com.ject.highfive.entry.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;

public record EntryScanRequest(
    @Schema(description = "QR에 담긴 값", example = "3f2a9c1e0b7d4e6a8c5f1b2d3e4f5a6b")
        @NotBlank(message = "QR 값이 없어요.")
        String qrToken) {}
