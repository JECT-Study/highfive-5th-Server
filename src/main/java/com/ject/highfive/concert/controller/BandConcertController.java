package com.ject.highfive.concert.controller;

import com.ject.highfive.concert.dto.BandConcertListResponse;
import com.ject.highfive.concert.service.BandConcertQueryService;
import com.ject.highfive.global.common.response.ApiResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "밴드", description = "밴드 생성·방 코드 합류·내 밴드·밴드 프로필 조회·수정·팀원 관리")
@RestController
@RequiredArgsConstructor
public class BandConcertController {

  private final BandConcertQueryService bandConcertQueryService;

  @Operation(
      summary = "밴드 공연 목록 조회",
      description =
          "밴드 프로필의 \"우리 밴드 공연\" 영역에 쓸 진행 중 공연 목록을 돌려준다. "
              + "로그인한 회원이면 누구나 볼 수 있다. 이 밴드가 주최하거나 참여 중인 끝나지 않은 공연만 나오며 "
              + "가까운 날짜 순(날짜 미정은 맨 뒤, 같은 날짜는 공연 ID 순)으로 정렬한다. D-day는 앱이 계산한다.\n\n"
              + "공연이 없으면 빈 배열을 돌려준다.\n\n"
              + "에러: BAND_004(없는 밴드·삭제된 밴드, 404), COMMON_004(bandId가 숫자가 아님)")
  @GetMapping("/api/v1/bands/{bandId}/concerts")
  public ApiResponse<BandConcertListResponse> getBandConcerts(
      @Parameter(description = "밴드 ID") @PathVariable Long bandId) {
    return ApiResponse.success(bandConcertQueryService.getBandConcerts(bandId));
  }
}
