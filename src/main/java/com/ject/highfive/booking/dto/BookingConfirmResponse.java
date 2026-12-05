package com.ject.highfive.booking.dto;

import io.swagger.v3.oas.annotations.media.Schema;

public record BookingConfirmResponse(@Schema(description = "입금 확인한 건수") int confirmedCount) {}
