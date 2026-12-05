package com.ject.highfive.booking.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import java.util.List;

// 입금 확인 (#41). 1개면 단건, 여러 개면 일괄
public record BookingConfirmRequest(
    @Schema(description = "입금 확인할 신청 ID 목록", example = "[1, 2]")
        @NotEmpty(message = "입금 확인할 신청을 골라 주세요.")
        List<@NotNull Long> bookingIds) {}
