package com.ject.highfive.notification.dto;

import com.ject.highfive.global.common.validation.EnumValue;
import com.ject.highfive.notification.entity.DevicePlatform;
import com.ject.highfive.notification.entity.DeviceToken;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record DeviceTokenRequest(
    @Schema(description = "FCM 등록 토큰")
        @NotBlank(message = "기기 토큰을 입력해 주세요.")
        @Size(max = DeviceToken.TOKEN_MAX_LENGTH, message = "기기 토큰은 512자 이하여야 합니다.")
        String token,
    @Schema(description = "IOS 또는 ANDROID")
        @NotBlank(message = "기기 종류를 입력해 주세요.")
        @EnumValue(enumClass = DevicePlatform.class, message = "IOS 또는 ANDROID여야 합니다.")
        String platform) {}
