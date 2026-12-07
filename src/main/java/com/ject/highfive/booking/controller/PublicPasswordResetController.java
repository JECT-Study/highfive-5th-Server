package com.ject.highfive.booking.controller;

import com.ject.highfive.booking.dto.PasswordResetCodeRequest;
import com.ject.highfive.booking.dto.PasswordResetCodeResponse;
import com.ject.highfive.booking.dto.PasswordResetRequest;
import com.ject.highfive.booking.dto.PasswordResetVerifyRequest;
import com.ject.highfive.booking.dto.PasswordResetVerifyResponse;
import com.ject.highfive.booking.service.PasswordResetService;
import com.ject.highfive.global.common.response.ApiResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

// 로그인 없이 부르는 관객 API. /api/v1/public/**는 SecurityConfig에서 공개 경로다
@Tag(name = "관객 비밀번호 분실", description = "문자 인증 후 내 티켓 비밀번호 재설정")
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/public/ticket-pages/{slug}/password-reset")
public class PublicPasswordResetController {

  private final PasswordResetService passwordResetService;

  @Operation(
      summary = "인증번호 받기",
      description =
          "신청한 휴대폰 번호로 6자리 인증번호를 문자로 보낸다. 3분 동안 유효하고, 다시 받으면 이전 인증번호는 못 쓴다. "
              + "같은 번호로는 1분에 1번, 하루 5번까지 받을 수 있다.\n\n"
              + "에러: COMMON_004(번호 형식), TICKET_001, BOOKING_014(이 번호로 신청한 내역 없음), "
              + "BOOKING_017(3번 틀려 잠김), BOOKING_020(1분 안 재요청), BOOKING_021(하루 5번 초과), "
              + "BOOKING_019(문자 발송 실패)")
  @PostMapping("/code")
  public ApiResponse<PasswordResetCodeResponse> sendCode(
      @Parameter(description = "신청 링크의 slug") @PathVariable String slug,
      @RequestBody @Valid PasswordResetCodeRequest request) {
    return ApiResponse.success(passwordResetService.sendCode(slug, request));
  }

  @Operation(
      summary = "인증번호 확인",
      description =
          "맞으면 '본인 인증이 완료됐어요'와 함께 새 비밀번호 설정에 쓸 resetToken을 준다. "
              + "3번 틀리면 5분 동안 잠긴다.\n\n"
              + "에러: COMMON_004, TICKET_001, BOOKING_015(만료), BOOKING_016(불일치), "
              + "BOOKING_017(3번 틀려 잠김)")
  @PostMapping("/verify")
  public ApiResponse<PasswordResetVerifyResponse> verify(
      @Parameter(description = "신청 링크의 slug") @PathVariable String slug,
      @RequestBody @Valid PasswordResetVerifyRequest request) {
    return ApiResponse.success(passwordResetService.verify(slug, request));
  }

  @Operation(
      summary = "새 비밀번호 설정",
      description =
          "인증 후 10분 안에 새 비밀번호를 정한다. 바꾸면 이전 비밀번호로는 조회할 수 없다. "
              + "성공하면 '비밀번호를 바꿨어요'를 보여 주고 티켓 조회 화면으로 보낸다.\n\n"
              + "에러: COMMON_004(4자리 숫자가 아님), BOOKING_004(확인 불일치), TICKET_001, "
              + "BOOKING_018(인증 만료·이미 사용)")
  @PutMapping("/password")
  public ApiResponse<Map<String, Object>> reset(
      @Parameter(description = "신청 링크의 slug") @PathVariable String slug,
      @RequestBody @Valid PasswordResetRequest request) {
    passwordResetService.reset(slug, request);
    return ApiResponse.success();
  }
}
