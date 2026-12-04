package com.ject.highfive.ticket.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;

// 계좌 주인은 비워 둘 수 없다. 바꾸려면 다른 사람을 지정한다 (#44)
public record AccountOwnerChangeRequest(
    @Schema(description = "새 계좌 주인 회원 ID", example = "15") @NotNull(message = "계좌 주인을 골라 주세요.")
        Long userId) {}
