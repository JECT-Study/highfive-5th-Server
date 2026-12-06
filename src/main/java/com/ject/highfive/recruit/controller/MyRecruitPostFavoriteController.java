package com.ject.highfive.recruit.controller;

import com.ject.highfive.global.common.response.ApiResponse;
import com.ject.highfive.global.common.response.PageResponse;
import com.ject.highfive.recruit.dto.RecruitPostSummaryResponse;
import com.ject.highfive.recruit.service.RecruitPostQueryService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.constraints.Max;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "모집 공고 찜", description = "공고 찜·찜 해제·내 찜 목록")
@RestController
@RequiredArgsConstructor
public class MyRecruitPostFavoriteController {

  private static final int DEFAULT_PAGE_SIZE = 10;
  private static final int MAX_PAGE_SIZE = 100;

  private final RecruitPostQueryService recruitPostQueryService;

  @Operation(
      summary = "내 찜 목록",
      description =
          "내가 찜한 공고를 최근에 찜한 순으로 페이지 단위로 돌려준다.\n\n"
              + "- 카드는 공고 목록과 같고 isFavorite는 항상 true\n"
              + "- 마감된 공고(마감일 지남·직접 마감)도 남고 status가 CLOSED\n"
              + "- 삭제된 공고·공연은 빠진다\n"
              + "- page는 1부터(1보다 작으면 1)·최대 10000, size 기본 10·최대 100(넘으면 100)\n\n"
              + "에러: COMMON_004(10000 넘는 page, 숫자가 아닌 page·size)")
  @GetMapping("/api/v1/users/me/recruit-post-favorites")
  public ApiResponse<PageResponse<RecruitPostSummaryResponse>> getMyFavorites(
      // offset((page-1)*size)이 int를 넘으면 Spring Data가 예외를 던져 500이 나므로 상한을 둔다
      @Parameter(description = "페이지(1부터, 최대 10000)")
          @RequestParam(defaultValue = "1")
          @Max(value = 10000, message = "페이지는 10000 이하여야 합니다.")
          int page,
      @Parameter(description = "페이지 크기(최대 100)") @RequestParam(defaultValue = "10") int size,
      @AuthenticationPrincipal Long userId) {
    return ApiResponse.success(
        recruitPostQueryService.getMyFavorites(userId, Math.max(page, 1), pageSize(size)));
  }

  private static int pageSize(int size) {
    if (size < 1) {
      return DEFAULT_PAGE_SIZE;
    }
    return Math.min(size, MAX_PAGE_SIZE);
  }
}
