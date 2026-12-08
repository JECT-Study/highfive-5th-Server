package com.ject.highfive.notification.controller;

import com.ject.highfive.global.common.response.ApiResponse;
import com.ject.highfive.notification.dto.DeviceTokenRequest;
import com.ject.highfive.notification.service.DeviceTokenService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "푸시 기기 토큰", description = "푸시를 받을 기기(FCM 토큰) 등록·삭제")
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/device-tokens")
public class DeviceTokenController {

  private final DeviceTokenService deviceTokenService;

  @Operation(
      summary = "푸시 기기 토큰 등록",
      description =
          "로그인한 기기의 FCM 토큰을 등록한다. 로그인 직후·앱 시작·토큰이 바뀔 때마다 불러도 된다(같은 값이면 결과가 같음).\n\n"
              + "- 회원당 기기 1대: 다른 기기에서 등록하면 이전 기기로는 푸시가 가지 않는다\n"
              + "- 같은 기기에서 다른 계정으로 로그인해 등록하면 이전 계정의 토큰은 지워진다\n"
              + "- 로그아웃·탈퇴하면 서버가 지운다\n\n"
              + "에러: COMMON_004(토큰 없음·512자 초과, IOS·ANDROID가 아닌 platform), "
              + "AUTH_004(탈퇴했거나 없는 회원)")
  @PutMapping
  public ApiResponse<Map<String, Object>> registerDeviceToken(
      @AuthenticationPrincipal Long userId, @RequestBody @Valid DeviceTokenRequest request) {
    deviceTokenService.register(userId, request);
    return ApiResponse.success();
  }

  @Operation(
      summary = "푸시 기기 토큰 삭제",
      description =
          "내 기기 토큰을 지운다. 앱에서 기기 푸시 권한을 껐을 때 부른다. 없어도 성공한다. "
              + "로그아웃은 서버가 알아서 지우므로 따로 부르지 않아도 된다.\n\n"
              + "에러: AUTH_004(탈퇴했거나 없는 회원)")
  @DeleteMapping
  public ApiResponse<Map<String, Object>> deleteDeviceToken(@AuthenticationPrincipal Long userId) {
    deviceTokenService.delete(userId);
    return ApiResponse.success();
  }
}
