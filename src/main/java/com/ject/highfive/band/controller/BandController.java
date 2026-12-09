package com.ject.highfive.band.controller;

import com.ject.highfive.band.dto.BandCreateRequest;
import com.ject.highfive.band.dto.BandCreateResponse;
import com.ject.highfive.band.dto.BandJoinRequest;
import com.ject.highfive.band.dto.BandJoinResponse;
import com.ject.highfive.band.dto.BandPreviewResponse;
import com.ject.highfive.band.dto.BandProfileResponse;
import com.ject.highfive.band.dto.BandUpdateRequest;
import com.ject.highfive.band.entity.Band;
import com.ject.highfive.band.service.BandJoinService;
import com.ject.highfive.band.service.BandProfileService;
import com.ject.highfive.band.service.BandProfileUpdateService;
import com.ject.highfive.band.service.BandService;
import com.ject.highfive.global.common.response.ApiResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "밴드", description = "밴드 생성·방 코드 합류·내 밴드·밴드 프로필 조회·수정·팀원 관리")
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/bands")
public class BandController {

  private final BandService bandService;
  private final BandJoinService bandJoinService;
  private final BandProfileService bandProfileService;
  private final BandProfileUpdateService bandProfileUpdateService;

  @Operation(
      summary = "방 코드로 합류 전 밴드 확인 조회",
      description =
          "방 코드(영문+숫자 4자리)에 해당하는 밴드 정보를 합류 전에 확인한다. "
              + "소문자·앞뒤 공백을 허용하며, 조회만 하고 합류 처리는 하지 않는다.\n\n"
              + "에러: BAND_002(없는 방 코드·삭제된 밴드, 404), BAND_003(이미 합류한 밴드, 409), "
              + "AUTH_004(탈퇴했거나 없는 회원), COMMON_004(방 코드 누락·형식)")
  @GetMapping("/preview")
  public ApiResponse<BandPreviewResponse> preview(
      @AuthenticationPrincipal Long userId,
      @Parameter(description = "방 코드 (영문+숫자 4자리). 소문자·앞뒤 공백 허용", example = "K7QX")
          @RequestParam
          @NotBlank(message = "방 코드는 필수입니다.")
          @Size(max = Band.INVITE_CODE_INPUT_MAX_LENGTH, message = Band.INVITE_CODE_FORMAT_MESSAGE)
          @Pattern(regexp = Band.INVITE_CODE_PATTERN, message = Band.INVITE_CODE_FORMAT_MESSAGE)
          String inviteCode) {
    return ApiResponse.success(bandJoinService.preview(userId, inviteCode));
  }

  @Operation(
      summary = "방 코드로 밴드 합류",
      description =
          "방 코드(영문+숫자 4자리)로 밴드에 팀원으로 바로 합류한다(승인 없음). 소문자로 보내도 된다. "
              + "나갔던 밴드에 다시 합류하면 팀원으로 돌아온다(예전 역할은 이어지지 않음). "
              + "합류하면 내 정보의 nextStep이 HOME이 된다.\n\n"
              + "에러: BAND_002(없는 방 코드·삭제된 밴드, 404), BAND_003(이미 합류한 밴드, 409), "
              + "AUTH_004(탈퇴했거나 없는 회원), COMMON_004(방 코드 누락·형식)")
  @PostMapping("/join")
  public ApiResponse<BandJoinResponse> join(
      @AuthenticationPrincipal Long userId, @RequestBody @Valid BandJoinRequest request) {
    return ApiResponse.success(bandJoinService.join(userId, request));
  }

  @Operation(
      operationId = "createBand",
      summary = "밴드 생성",
      description =
          "밴드를 만들고 만든 회원을 대표자로 등록한 뒤 방 코드(영문 대문자+숫자 4자리)를 발급한다. "
              + "장르·포지션·지역·연주 기간 코드는 코드 목록 조회 API의 code를 쓴다. "
              + "장르 기타(ETC)·포지션 직접입력(CUSTOM)을 고르면 직접 입력 값을 함께 보낸다.\n\n"
              + "에러: AUTH_004(탈퇴했거나 없는 회원), "
              + "COMMON_004(필드 누락·형식, 없는 코드, 직접 입력 값 누락·형식, 이름·소개 누락·형식)")
  @PostMapping
  @ResponseStatus(HttpStatus.CREATED)
  public ApiResponse<BandCreateResponse> create(
      @AuthenticationPrincipal Long userId, @RequestBody @Valid BandCreateRequest request) {
    // 본문 status는 ApiResponseStatusAdvice가 201로 맞춘다
    return ApiResponse.success(bandService.create(userId, request));
  }

  @Operation(
      summary = "밴드 프로필 조회",
      description =
          "밴드 정보·장르·포지션·SNS 링크·사진·영상 링크와 지금 속한 팀원 목록을 돌려준다. "
              + "로그인한 회원이면 누구나 볼 수 있다(모집 공고·참여 팀 정보에서도 연다). "
              + "팀원 포지션은 개인 프로필 포지션이다. "
              + "isMyBand가 true면 내 밴드이고(문의하기 버튼 숨김), 방 코드는 팀원에게만 준다.\n\n"
              + "에러: BAND_004(없는 밴드·삭제된 밴드, 404), COMMON_004(bandId가 숫자가 아님)")
  @GetMapping("/{bandId}")
  public ApiResponse<BandProfileResponse> getProfile(
      @AuthenticationPrincipal Long userId, @PathVariable Long bandId) {
    return ApiResponse.success(bandProfileService.getProfile(userId, bandId));
  }

  @Operation(
      summary = "밴드 프로필 수정",
      description =
          "밴드 프로필을 요청 값으로 통째로 바꾼다(보내지 않은 SNS·사진·영상 목록은 지운다). "
              + "지금 속한 팀원이면 대표자·팀원 누구나 고칠 수 있다. 기본 정보 검증은 밴드 생성과 같고, "
              + "SNS 링크 3개·사진 10장·영상 링크 5개까지, 링크는 http(s)만 받는다. "
              + "목록 순서가 표시 순서다. 응답은 수정된 밴드 프로필(조회와 같은 형태).\n\n"
              + "에러: BAND_004(없는 밴드·삭제된 밴드, 404), AUTH_005(이 밴드의 팀원이 아님, 403), "
              + "COMMON_004(필드 누락·형식, 없는 코드, 직접 입력 값, 링크 개수·형식)")
  @PutMapping("/{bandId}")
  public ApiResponse<BandProfileResponse> updateBandProfile(
      @AuthenticationPrincipal Long userId,
      @PathVariable Long bandId,
      @RequestBody @Valid BandUpdateRequest request) {
    return ApiResponse.success(bandProfileUpdateService.update(userId, bandId, request));
  }
}
