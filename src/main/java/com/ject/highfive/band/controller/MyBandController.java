package com.ject.highfive.band.controller;

import com.ject.highfive.band.dto.MyBandListResponse;
import com.ject.highfive.band.service.MyBandService;
import com.ject.highfive.global.common.response.ApiResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "밴드", description = "밴드 생성·방 코드 합류·내 밴드·밴드 프로필 조회·수정·팀원 관리")
@RestController
@RequiredArgsConstructor
public class MyBandController {

  private final MyBandService myBandService;

  @Operation(
      summary = "내 밴드 목록",
      description =
          "마이페이지·홈의 밴드 카드와 공연 만들기의 밴드 선택에 쓸, 내가 지금 속한 밴드 목록을 합류한 순서로 돌려준다. "
              + "나간 밴드와 삭제된 밴드는 빠진다. 카드마다 내 역할(대표자·팀원)·방 코드·장르·팀원 수를 함께 준다. "
              + "속한 밴드가 없으면 빈 배열(앱은 밴드 만들기·방 코드로 합류하기를 보여 준다).\n\n"
              + "에러: AUTH_004(탈퇴했거나 없는 회원)")
  @GetMapping("/api/v1/users/me/bands")
  public ApiResponse<MyBandListResponse> getMyBands(@AuthenticationPrincipal Long userId) {
    return ApiResponse.success(myBandService.getMyBands(userId));
  }
}
