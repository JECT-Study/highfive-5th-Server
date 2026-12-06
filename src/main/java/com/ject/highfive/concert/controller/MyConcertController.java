package com.ject.highfive.concert.controller;

import com.ject.highfive.concert.dto.MyConcertResponse;
import com.ject.highfive.concert.dto.MyConcertType;
import com.ject.highfive.concert.service.MyConcertQueryService;
import com.ject.highfive.global.common.response.ApiResponse;
import com.ject.highfive.global.common.response.PageResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.constraints.Max;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "합동공연", description = "합동공연 생성·조회·수정")
@RestController
@RequiredArgsConstructor
public class MyConcertController {

  private static final int DEFAULT_PAGE_SIZE = 10;
  private static final int MAX_PAGE_SIZE = 100;

  private final MyConcertQueryService myConcertQueryService;

  @Operation(
      summary = "내 공연 목록",
      description =
          "내가 지금 속한 밴드가 참여 중인(주최 포함) 공연을 돌려준다. 삭제된 공연은 빠진다. "
              + "두 팀으로 같은 공연에 참여해도 한 번만 나오고 myBands에 둘 다 담긴다.\n\n"
              + "- type=ONGOING: 공연 날짜가 오늘 이후이거나 미정. 가까운 날짜 순, 미정은 맨 뒤\n"
              + "- type=PAST: 공연 날짜가 지난 공연(다음 날 0시부터). 최근 공연 순\n"
              + "- status: 공연이 끝났으면(공연 날짜 다음 날부터) ENDED, 아니면 PREPARING·SELLING\n"
              + "- page는 1부터(1보다 작으면 1)·최대 10000, size 기본 10·최대 100(넘으면 100)\n\n"
              + "에러: COMMON_004(type 누락·목록에 없는 값, 10000 넘는 page, 숫자가 아닌 page·size)")
  @GetMapping("/api/v1/users/me/concerts")
  public ApiResponse<PageResponse<MyConcertResponse>> getMyConcerts(
      @AuthenticationPrincipal Long userId,
      @Parameter(description = "ONGOING(진행 중) / PAST(지난 공연)") @RequestParam MyConcertType type,
      // offset((page-1)*size)이 int를 넘으면 Spring Data가 예외를 던져 500이 나므로 상한을 둔다
      @Parameter(description = "페이지(1부터, 최대 10000)")
          @RequestParam(defaultValue = "1")
          @Max(value = 10000, message = "페이지는 10000 이하여야 합니다.")
          int page,
      @Parameter(description = "페이지 크기(최대 100)") @RequestParam(defaultValue = "10") int size) {
    return ApiResponse.success(
        myConcertQueryService.getMyConcerts(userId, type, Math.max(page, 1), pageSize(size)));
  }

  private static int pageSize(int size) {
    if (size < 1) {
      return DEFAULT_PAGE_SIZE;
    }
    return Math.min(size, MAX_PAGE_SIZE);
  }
}
