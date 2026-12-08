package com.ject.highfive.user.controller;

import com.ject.highfive.global.common.response.ApiResponse;
import com.ject.highfive.user.dto.MyInfoResponse;
import com.ject.highfive.user.dto.NicknameAvailabilityResponse;
import com.ject.highfive.user.dto.NotificationSettingRequest;
import com.ject.highfive.user.dto.NotificationSettingResponse;
import com.ject.highfive.user.dto.ProfileUpdateRequest;
import com.ject.highfive.user.dto.ProfileUpdateResponse;
import com.ject.highfive.user.dto.TermAgreementRequest;
import com.ject.highfive.user.dto.TermAgreementResponse;
import com.ject.highfive.user.dto.WithdrawalCheckResponse;
import com.ject.highfive.user.service.TermService;
import com.ject.highfive.user.service.UserNotificationSettingService;
import com.ject.highfive.user.service.UserProfileService;
import com.ject.highfive.user.service.UserWithdrawalService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "사용자", description = "내 정보·약관 동의·개인 프로필·푸시 알림 설정·회원 탈퇴")
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/users")
public class UserController {

  private final UserProfileService userProfileService;
  private final TermService termService;
  private final UserWithdrawalService userWithdrawalService;
  private final UserNotificationSettingService userNotificationSettingService;

  @Operation(
      summary = "내 정보 조회",
      description =
          "앱 실행 시 회원 상태·프로필과 이동할 화면(nextStep)을 돌려준다. PENDING 회원도 호출할 수 있다.\n\n"
              + "에러: AUTH_001, AUTH_002, AUTH_003, AUTH_004(탈퇴했거나 없는 회원)\n\n"
              + "필수 약관이 개정되면 ACTIVE 회원도 다시 TERMS가 된다. "
              + "hasBand는 살아 있는 밴드에 지금 속해(ACTIVE) 있는지이고, "
              + "약관·프로필을 마친 뒤 hasBand가 false면 BAND_START, true면 HOME")
  @GetMapping("/me")
  public ApiResponse<MyInfoResponse> getMyInfo(@AuthenticationPrincipal Long userId) {
    return ApiResponse.success(userProfileService.getMyInfo(userId));
  }

  @Operation(
      summary = "약관 동의",
      description =
          "약관 목록 조회에서 받은 약관 각각의 동의·거부를 저장하고 다음 화면을 돌려준다. "
              + "약관 개정 후 재동의에도 쓴다. 회원 상태는 바꾸지 않는다(ACTIVE는 프로필 저장 때).\n\n"
              + "에러: USER_003(필수 약관 거부), AUTH_004(탈퇴했거나 없는 회원), "
              + "COMMON_004(필드 누락, 없는 약관·지난 버전·중복 termId, 시행 중인 필수 약관 누락 → "
              + "약관 목록을 다시 조회)")
  @PostMapping("/me/term-agreements")
  public ApiResponse<TermAgreementResponse> agreeTerms(
      @AuthenticationPrincipal Long userId, @RequestBody @Valid TermAgreementRequest request) {
    return ApiResponse.success(termService.agree(userId, request));
  }

  @Operation(
      summary = "닉네임 사용 가능 여부",
      description =
          "닉네임 형식(2~10자, 한글·영문·숫자)과 중복을 확인한다. 영문 대소문자는 구분하고, 내 현재 닉네임은 사용 가능. "
              + "중복·형식 오류도 에러가 아니라 200 + available: false와 사유(reason)로 돌려준다.\n\n"
              + "에러: COMMON_004(nickname 파라미터 없음)")
  @GetMapping("/nickname-availability")
  public ApiResponse<NicknameAvailabilityResponse> checkNicknameAvailability(
      @AuthenticationPrincipal Long userId,
      @Parameter(description = "확인할 닉네임 (URL 인코딩)") @RequestParam String nickname) {
    return ApiResponse.success(userProfileService.checkNicknameAvailability(userId, nickname));
  }

  @Operation(
      summary = "개인 프로필 저장",
      description =
          "닉네임·선호 장르·연주 포지션·사진을 저장한다. 온보딩 중(PENDING)이면 ACTIVE로 바꾼다. 마이페이지 수정에도 쓴다.\n\n"
              + "장르·포지션은 여러 개를 고른다. 장르 기타(ETC)·포지션 직접입력(CUSTOM)을 고르면 "
              + "genreCustomName·positionCustomName을 함께 보낸다.\n\n"
              + "에러: USER_001(닉네임 중복), USER_003(필수 약관 미동의), AUTH_004(탈퇴했거나 없는 회원), "
              + "COMMON_004(필드 누락·형식, 없는 코드, 직접 입력 값 누락·형식)")
  @PutMapping("/me/profile")
  public ApiResponse<ProfileUpdateResponse> updateProfile(
      @AuthenticationPrincipal Long userId, @RequestBody @Valid ProfileUpdateRequest request) {
    return ApiResponse.success(userProfileService.updateProfile(userId, request));
  }

  @Operation(
      summary = "푸시 알림 설정 조회",
      description =
          "계정 설정의 푸시 알림 항목별 설정 4개를 돌려준다. 가입하면 모두 true.\n\n"
              + "chatEnabled(채팅 메시지·문의), inviteEnabled(초대와 합류·대표자 위임·계좌 주인 지정), "
              + "concertEnabled(공연 소식), ticketEnabled(티켓 취소·환불). "
              + "\"푸시 알림 받기\"는 서버에 따로 없고, 앱이 4개가 모두 false인지로 보여 준다.\n\n"
              + "에러: AUTH_004(탈퇴했거나 없는 회원)")
  @GetMapping("/me/notification-settings")
  public ApiResponse<NotificationSettingResponse> getNotificationSettings(
      @AuthenticationPrincipal Long userId) {
    return ApiResponse.success(userNotificationSettingService.get(userId));
  }

  @Operation(
      summary = "푸시 알림 설정 저장",
      description =
          "푸시 알림 항목별 설정 4개를 한 번에 저장하고 저장된 값을 돌려준다. "
              + "\"푸시 알림 받기\"를 끄면 앱이 4개를 모두 false로 보낸다. "
              + "설정은 푸시 발송만 막고, 알림 페이지에는 그대로 쌓인다.\n\n"
              + "에러: COMMON_004(4개 중 빠진 값), AUTH_004(탈퇴했거나 없는 회원)")
  @PutMapping("/me/notification-settings")
  public ApiResponse<NotificationSettingResponse> updateNotificationSettings(
      @AuthenticationPrincipal Long userId,
      @RequestBody @Valid NotificationSettingRequest request) {
    return ApiResponse.success(userNotificationSettingService.update(userId, request));
  }

  @Operation(
      summary = "탈퇴 가능 여부 조회",
      description =
          "탈퇴 화면에서 지금 탈퇴할 수 있는지, 무엇이 막는지(blockers), 함께 삭제될 밴드(bandsToDelete)를 돌려준다. "
              + "막는 항목이 있어도 에러가 아니라 200 + withdrawable: false.\n\n"
              + "막는 이유(type): LEADER_HAS_MEMBERS(다른 팀원이 있는 밴드의 대표자 → 위임 필요), "
              + "CONCERT_NOT_ENDED(혼자인 밴드가 주최·참여 중인 공연이 끝나지 않음, 날짜 미정 포함), "
              + "REFUND_PENDING(혼자인 밴드가 주최한 공연에 환불 필요·입금 확인 필요 취소 신청이 남음)\n\n"
              + "에러: AUTH_004(탈퇴했거나 없는 회원)")
  @GetMapping("/me/withdrawal-check")
  public ApiResponse<WithdrawalCheckResponse> checkWithdrawal(
      @AuthenticationPrincipal Long userId) {
    return ApiResponse.success(userWithdrawalService.check(userId));
  }

  @Operation(
      summary = "회원 탈퇴",
      description =
          "탈퇴 가능 여부 조회와 같은 조건을 다시 확인한 뒤 탈퇴한다. 밴드 소속 행을 삭제하고, 다른 팀원이 없는 밴드는 삭제한다. "
              + "닉네임·사진·프로필 사진 파일(S3)·장르·포지션·찜·소셜 연결·기기 토큰·받은 알림·리프레시 토큰을 지운다"
              + "(같은 소셜 계정으로 다시 로그인하면 새 회원). "
              + "글·댓글·채팅·티켓 기록은 남고 작성자는 \"탈퇴한 사용자\"로 보인다. "
              + "앱은 성공하면 저장한 토큰을 지우고 로그인 화면으로 이동한다.\n\n"
              + "에러: USER_006(탈퇴를 막는 조건이 남음 → 탈퇴 가능 여부 조회로 확인), AUTH_004(탈퇴했거나 없는 회원)")
  @DeleteMapping("/me")
  public ApiResponse<Map<String, Object>> withdraw(@AuthenticationPrincipal Long userId) {
    userWithdrawalService.withdraw(userId);
    return ApiResponse.success();
  }
}
