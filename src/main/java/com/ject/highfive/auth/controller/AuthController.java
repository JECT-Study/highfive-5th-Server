package com.ject.highfive.auth.controller;

import com.ject.highfive.auth.dto.LoginRequest;
import com.ject.highfive.auth.dto.LoginResponse;
import com.ject.highfive.auth.dto.ReviewLoginRequest;
import com.ject.highfive.auth.dto.TokenRefreshRequest;
import com.ject.highfive.auth.dto.TokenResponse;
import com.ject.highfive.auth.service.AuthService;
import com.ject.highfive.auth.service.ReviewLoginService;
import com.ject.highfive.auth.service.SocialLoginService;
import com.ject.highfive.global.common.response.ApiResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.security.SecurityRequirements;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "인증", description = "소셜 로그인·토큰 재발급·로그아웃")
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/auth")
public class AuthController {

  private final AuthService authService;
  private final SocialLoginService socialLoginService;
  private final ReviewLoginService reviewLoginService;

  @Operation(
      summary = "소셜 로그인",
      description =
          "앱 SDK로 받은 소셜 ID 토큰을 검증하고 서비스 토큰을 발급한다. 처음이면 가입(PENDING)까지 처리한다.\n\n"
              + "애플 로그인은 선택 필드 authorizationCode를 함께 보내면 "
              + "서버가 refresh token으로 교환·암호화해 저장하고 탈퇴 시 폐기한다.\n\n"
              + "에러: AUTH_006(소셜 토큰 검증 실패), AUTH_007(지원하지 않는 provider), "
              + "AUTH_010(이용 제한 계정 — data에 reason·restrictedUntil·contactEmail 포함), "
              + "COMMON_004\n\n"
              + "nextStep은 필수 약관 미동의면 TERMS, 닉네임이 없으면 PROFILE, "
              + "살아 있는 밴드에 지금 속해(ACTIVE) 있지 않으면 BAND_START, 그 외는 HOME")
  @SecurityRequirements
  @PostMapping("/login/{provider}")
  public ApiResponse<LoginResponse> login(
      @Parameter(
              description = "로그인한 소셜 서비스 (애플은 iOS만)",
              schema = @Schema(allowableValues = {"kakao", "google", "apple"}))
          @PathVariable
          String provider,
      @RequestBody @Valid LoginRequest request) {
    return ApiResponse.success(
        socialLoginService.login(provider, request.token(), request.authorizationCode()));
  }

  @Operation(
      summary = "심사 테스터 로그인",
      description =
          "스토어 심사 테스터용 아이디·비밀번호 로그인. 운영자가 DB에 미리 만든 심사용 계정만 로그인할 수 있고, "
              + "앱은 숨은 진입 동작으로 연 입력 화면에서만 호출한다. 응답은 소셜 로그인과 같다.\n\n"
              + "에러: AUTH_011(아이디·비밀번호 불일치, 없는 아이디·탈퇴 회원 포함), "
              + "AUTH_010(이용 제한 계정 — data에 reason·restrictedUntil·contactEmail 포함), COMMON_004")
  @SecurityRequirements
  @PostMapping("/login/review")
  public ApiResponse<LoginResponse> reviewLogin(@RequestBody @Valid ReviewLoginRequest request) {
    return ApiResponse.success(reviewLoginService.login(request.loginId(), request.password()));
  }

  @Operation(
      summary = "토큰 재발급",
      description =
          "리프레시 토큰으로 액세스·리프레시 토큰을 둘 다 새로 발급한다. 앱은 AUTH_002를 받았을 때만 호출한다.\n\n"
              + "에러: AUTH_008(다른 기기에서 로그인되어 로그아웃됨 → \"다른 기기 로그인\" 안내 후 로그인 화면), "
              + "AUTH_010(이용 제한 계정 — data에 reason·restrictedUntil·contactEmail 포함), "
              + "AUTH_004(리프레시 토큰 만료·잘못됨·로그아웃됨·이미 쓴 토큰·탈퇴 회원 → 로그인 화면), COMMON_004")
  @SecurityRequirements
  @PostMapping("/refresh")
  public ApiResponse<TokenResponse> refresh(@RequestBody @Valid TokenRefreshRequest request) {
    return ApiResponse.success(authService.refresh(request.refreshToken()));
  }

  @Operation(
      summary = "로그아웃",
      description =
          "서버에 저장된 리프레시 토큰과 이 계정의 푸시 기기 토큰을 삭제한다. "
              + "이용 제한 회원의 안내 화면 로그아웃 버튼을 위해 제한 중에도 유효한 토큰이면 허용한다. "
              + "앱은 응답과 상관없이 저장된 토큰을 지운다.\n\n"
              + "에러: AUTH_001, AUTH_002, AUTH_003")
  @PostMapping("/logout")
  public ApiResponse<Map<String, Object>> logout(@AuthenticationPrincipal Long userId) {
    authService.logout(userId);
    return ApiResponse.success();
  }
}
