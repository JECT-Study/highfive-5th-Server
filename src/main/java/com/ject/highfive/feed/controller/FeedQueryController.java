package com.ject.highfive.feed.controller;

import com.ject.highfive.feed.dto.FeedDetailResponse;
import com.ject.highfive.feed.dto.FeedListItemResponse;
import com.ject.highfive.feed.dto.FeedNoticeItemResponse;
import com.ject.highfive.feed.entity.FeedScope;
import com.ject.highfive.feed.entity.FeedSort;
import com.ject.highfive.feed.service.FeedQueryService;
import com.ject.highfive.global.common.response.ApiResponse;
import com.ject.highfive.global.common.response.PageResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.constraints.Max;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

// 목록·공지는 공연 아래(/concerts/{concertId}/feeds), 상세는 feedId만으로 본다 (API 명세 4.2~4.4)
@Tag(name = "피드 조회", description = "피드 글 목록·공지 목록·상세")
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1")
public class FeedQueryController {

  private static final int DEFAULT_PAGE_SIZE = 10;
  private static final int MAX_PAGE_SIZE = 100;

  private final FeedQueryService queryService;

  @Operation(
      summary = "피드 글 목록",
      description =
          "공지를 뺀 글 목록. 참여 팀 멤버만 본다. 전체 공개 글과 내 밴드가 공개 대상인 글이 나온다.\n\n"
              + "- scope: ALL(기본, 전체 공개 + 우리 팀 글), TEAM(내가 속한 모든 밴드가 쓴 글만)\n"
              + "- sort: LATEST(기본), OLDEST\n"
              + "- page는 1부터(1보다 작으면 1)·최대 10000, size 기본 10·최대 100(넘으면 100)\n"
              + "- bodyPreview는 본문 앞 100자, thumbnailUrl은 사진 첫 장(없으면 null)\n\n"
              + "에러: COMMON_004(잘못된 scope·sort, 10000 넘는 page), CONCERT_001(공연 없음·삭제됨), "
              + "AUTH_005(참여 팀 멤버가 아님)")
  @GetMapping("/concerts/{concertId}/feeds")
  public ApiResponse<PageResponse<FeedListItemResponse>> list(
      @Parameter(description = "공연 ID") @PathVariable Long concertId,
      @Parameter(description = "ALL / TEAM") @RequestParam(defaultValue = "ALL") FeedScope scope,
      @Parameter(description = "LATEST / OLDEST") @RequestParam(defaultValue = "LATEST")
          FeedSort sort,
      // offset((page-1)*size)이 int를 넘으면 Spring Data가 예외를 던져 500이 나므로 상한을 둔다
      @Parameter(description = "페이지(1부터, 최대 10000)")
          @RequestParam(defaultValue = "1")
          @Max(value = 10000, message = "페이지는 10000 이하여야 합니다.")
          int page,
      @Parameter(description = "페이지 크기(최대 100)") @RequestParam(defaultValue = "10") int size,
      @AuthenticationPrincipal Long userId) {
    return ApiResponse.success(
        queryService.list(concertId, userId, scope, sort, Math.max(page, 1), pageSize(size)));
  }

  @Operation(
      summary = "공지 목록",
      description =
          "공지만 최신순으로 본다. 피드 탭 상단 영역(page=1&size=2, 더보기는 hasNext로 판단)과 "
              + "공지사항 목록 화면(페이징)이 같이 쓴다. scope는 글 목록과 같다.\n\n"
              + "에러: COMMON_004(잘못된 scope, 10000 넘는 page), CONCERT_001(공연 없음·삭제됨), "
              + "AUTH_005(참여 팀 멤버가 아님)")
  @GetMapping("/concerts/{concertId}/feeds/notices")
  public ApiResponse<PageResponse<FeedNoticeItemResponse>> listNotices(
      @Parameter(description = "공연 ID") @PathVariable Long concertId,
      @Parameter(description = "ALL / TEAM") @RequestParam(defaultValue = "ALL") FeedScope scope,
      @Parameter(description = "페이지(1부터, 최대 10000)")
          @RequestParam(defaultValue = "1")
          @Max(value = 10000, message = "페이지는 10000 이하여야 합니다.")
          int page,
      @Parameter(description = "페이지 크기(최대 100)") @RequestParam(defaultValue = "10") int size,
      @AuthenticationPrincipal Long userId) {
    return ApiResponse.success(
        queryService.listNotices(concertId, userId, scope, Math.max(page, 1), pageSize(size)));
  }

  @Operation(
      summary = "피드 글 상세",
      description =
          "글 한 건. 참여 팀 멤버만, TEAM 글은 공개 대상 밴드의 멤버만 본다. 댓글은 댓글 목록 API로 따로 부른다.\n\n"
              + "에러: CONCERT_004(글 없음), CONCERT_001(공연 없음·삭제됨), "
              + "AUTH_005(참여 팀 멤버가 아님, TEAM 글의 공개 대상이 아님)")
  @GetMapping("/feeds/{feedId}")
  public ApiResponse<FeedDetailResponse> detail(
      @Parameter(description = "글 ID") @PathVariable Long feedId,
      @AuthenticationPrincipal Long userId) {
    return ApiResponse.success(queryService.detail(feedId, userId));
  }

  // 컨벤션의 페이징 규칙(size 기본 10, 최대 100)을 이 API에서 맞춘다. 전역 설정은 팀이 정할 때
  private static int pageSize(int size) {
    if (size < 1) {
      return DEFAULT_PAGE_SIZE;
    }
    return Math.min(size, MAX_PAGE_SIZE);
  }
}
