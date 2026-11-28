package com.ject.highfive.band.controller;

import com.ject.highfive.band.dto.BandCreateRequest;
import com.ject.highfive.band.dto.BandCreateResponse;
import com.ject.highfive.band.dto.BandJoinRequest;
import com.ject.highfive.band.dto.BandJoinResponse;
import com.ject.highfive.band.dto.BandNameAvailabilityResponse;
import com.ject.highfive.band.service.BandJoinService;
import com.ject.highfive.band.service.BandService;
import com.ject.highfive.global.common.response.ApiResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "밴드", description = "밴드 생성·이름 확인·방 코드 합류")
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/bands")
public class BandController {

  private final BandService bandService;
  private final BandJoinService bandJoinService;

  @Operation(
      summary = "방 코드로 밴드 합류",
      description =
          "방 코드(영문+숫자 4자리)로 밴드에 팀원으로 바로 합류한다(승인 없음). 소문자로 보내도 된다. "
              + "나갔던 밴드에 다시 합류하면 팀원으로 돌아온다(예전 역할·파트는 이어지지 않음). "
              + "합류하면 내 정보의 nextStep이 HOME이 된다.\n\n"
              + "에러: BAND_002(없는 방 코드·삭제된 밴드, 404), BAND_003(이미 합류한 밴드, 409), "
              + "USER_005(사용자 없음), COMMON_004(방 코드 누락·형식)")
  @PostMapping("/join")
  public ApiResponse<BandJoinResponse> join(
      @AuthenticationPrincipal Long userId, @RequestBody @Valid BandJoinRequest request) {
    return ApiResponse.success(bandJoinService.join(userId, request));
  }

  @Operation(
      summary = "밴드 이름 사용 가능 여부",
      description =
          "밴드 이름 형식(1~10자, 한글·영문·숫자)과 중복을 확인한다. 살아 있는 밴드끼리만 비교하고 영문 대소문자는 구분한다. "
              + "형식·중복 오류도 에러가 아니라 200 + available: false와 사유(reason)로 돌려준다.\n\n"
              + "에러: COMMON_004(name 파라미터 없음)")
  @GetMapping("/name-availability")
  public ApiResponse<BandNameAvailabilityResponse> checkNameAvailability(
      @Parameter(description = "확인할 밴드 이름 (URL 인코딩)") @RequestParam String name) {
    return ApiResponse.success(bandService.checkNameAvailability(name));
  }

  @Operation(
      summary = "밴드 생성",
      description =
          "밴드를 만들고 만든 회원을 대표자로 등록한 뒤 방 코드(영문 대문자+숫자 4자리)를 발급한다. "
              + "장르·포지션·지역·연주 기간 코드는 코드 목록 조회 API의 code를 쓴다. "
              + "장르 기타(ETC)·포지션 직접입력(CUSTOM)을 고르면 직접 입력 값을 함께 보낸다.\n\n"
              + "에러: BAND_001(이름 중복, 409), USER_005(사용자 없음), "
              + "COMMON_004(필드 누락·형식, 없는 코드, 직접 입력 값 누락·형식, 팀원 수 범위)")
  @PostMapping
  @ResponseStatus(HttpStatus.CREATED)
  public ApiResponse<BandCreateResponse> create(
      @AuthenticationPrincipal Long userId, @RequestBody @Valid BandCreateRequest request) {
    // 본문 status는 ApiResponseStatusAdvice가 201로 맞춘다
    return ApiResponse.success(bandService.create(userId, request));
  }
}
