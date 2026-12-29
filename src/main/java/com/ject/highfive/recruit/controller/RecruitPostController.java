package com.ject.highfive.recruit.controller;

import com.ject.highfive.code.entity.GenreCode;
import com.ject.highfive.concert.entity.Genre;
import com.ject.highfive.global.common.response.ApiResponse;
import com.ject.highfive.global.common.response.PageResponse;
import com.ject.highfive.recruit.dto.BandSearchRequest;
import com.ject.highfive.recruit.dto.BandSummaryResponse;
import com.ject.highfive.recruit.dto.RecruitPostCreateResponse;
import com.ject.highfive.recruit.dto.RecruitPostDetailResponse;
import com.ject.highfive.recruit.dto.RecruitPostRequest;
import com.ject.highfive.recruit.dto.RecruitPostSearchRequest;
import com.ject.highfive.recruit.dto.RecruitPostSummaryResponse;
import com.ject.highfive.recruit.entity.WantedCareerLevel;
import com.ject.highfive.recruit.service.RecruitPostQueryService;
import com.ject.highfive.recruit.service.RecruitPostService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "모집 공고", description = "모집 공고 작성·수정·마감·삭제·목록·상세, 팀 검색")
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1")
public class RecruitPostController {

  private static final int DEFAULT_PAGE_SIZE = 10;
  private static final int MAX_PAGE_SIZE = 100;

  private final RecruitPostService recruitPostService;
  private final RecruitPostQueryService recruitPostQueryService;

  @Operation(
      summary = "모집 공고 목록·검색",
      description =
          "공고를 최신 등록순으로 페이지 단위로 돌려준다. 삭제된 공고·공연은 빠지고 마감 공고는 기본으로 포함된다.\n\n"
              + "- region: 하나. genre·careerLevel: 여러 개(같은 이름 반복). 장르는 하나라도 맞으면 포함\n"
              + "- careerLevel로 거르면 무관(ANY) 공고는 항상 포함\n"
              + "- keyword: 공연 제목·지역(공연 주소)에서 찾음, 최대 50자\n"
              + "- hideClosed=true면 마감 공고(마감일 지남·직접 마감)를 뺀다. 마감일이 오늘인 공고는 남는다\n"
              + "- page는 1부터(1보다 작으면 1)·최대 10000, size 기본 10·최대 100(넘으면 100)\n"
              + "- isMine: 내가 주최 밴드의 대표자인 공고(마감돼도 true). 로그인하지 않았으면 false\n\n"
              + "에러: COMMON_004(목록에 없는 genre·careerLevel 코드, 50자 넘는 키워드, "
              + "10000 넘는 page, 숫자가 아닌 page·size, true/false가 아닌 hideClosed)")
  @GetMapping("/recruit-posts")
  public ApiResponse<PageResponse<RecruitPostSummaryResponse>> search(
      @Parameter(description = "공연 지역 코드", example = "SEOUL") @RequestParam(required = false)
          String region,
      @Parameter(description = "장르 코드, 여러 개 가능") @RequestParam(required = false) List<Genre> genre,
      @Parameter(description = "모집 팀 연주 기간 코드, 여러 개 가능") @RequestParam(required = false)
          List<WantedCareerLevel> careerLevel,
      @Parameter(description = "검색어(공연 제목·지역(공연 주소))")
          @RequestParam(required = false)
          @Size(max = 50, message = "검색어는 50자 이하여야 합니다.")
          String keyword,
      @Parameter(description = "마감된 공고 숨기기(기본 false)") @RequestParam(defaultValue = "false")
          boolean hideClosed,
      // offset((page-1)*size)이 int를 넘으면 Spring Data가 예외를 던져 500이 나므로 상한을 둔다
      @Parameter(description = "페이지(1부터, 최대 10000)")
          @RequestParam(defaultValue = "1")
          @Max(value = 10000, message = "페이지는 10000 이하여야 합니다.")
          int page,
      @Parameter(description = "페이지 크기(최대 100)") @RequestParam(defaultValue = "10") int size,
      @AuthenticationPrincipal Long userId) {
    return ApiResponse.success(
        recruitPostQueryService.search(
            new RecruitPostSearchRequest(region, genre, careerLevel, keyword, hideClosed),
            Math.max(page, 1),
            pageSize(size),
            userId));
  }

  // 컨벤션의 페이징 규칙(size 기본 10, 최대 100)을 이 API에서 맞춘다. 전역 설정은 팀이 정할 때 (스펙 4.3)
  private static int pageSize(int size) {
    if (size < 1) {
      return DEFAULT_PAGE_SIZE;
    }
    return Math.min(size, MAX_PAGE_SIZE);
  }

  @Operation(
      summary = "팀 검색",
      description =
          "밴드 이름·필터로 팀을 찾는다. 최신 등록순, 페이지 단위.\n\n"
              + "- keyword: 선택, 있으면 밴드 이름에 포함되는 팀만(대소문자 무시), 최대 50자\n"
              + "- region: 하나. genre·careerLevel: 여러 개(같은 이름 반복). 장르는 하나라도 맞으면 포함\n"
              + "- sigungu: 밴드 활동 지역의 시·군·구 코드, 여러 개. 고른 구 중 하나라도 맞거나 "
              + "그 구의 시·도 전체(ALL)인 밴드를 포함. ALL을 보내면 시·군·구로 거르지 않음\n"
              + "- careerLevel에 ANY가 있으면 연주 기간으로 거르지 않음(공고 탭과 같은 필터를 보내도 됨)\n"
              + "- page는 1부터(1보다 작으면 1)·최대 10000, size 기본 10·최대 100(넘으면 100)\n"
              + "- 삭제된 밴드는 나오지 않음\n"
              + "- 목록에 없는 region·sigungu 코드는 오류 없이 빈 목록(2.5와 같음)\n\n"
              + "에러: COMMON_004(keyword 50자 초과, 목록에 없는 genre·careerLevel 코드, "
              + "10000 넘는 page, 숫자가 아닌 page·size)")
  @GetMapping("/recruit-posts/bands")
  public ApiResponse<PageResponse<BandSummaryResponse>> searchBands(
      @Parameter(description = "검색어(밴드 이름), 없으면 조건 없음", example = "새벽")
          @RequestParam(required = false)
          @Size(max = 50, message = "검색어는 50자 이하여야 합니다.")
          String keyword,
      @Parameter(description = "밴드 지역 코드", example = "SEOUL") @RequestParam(required = false)
          String region,
      @Parameter(description = "밴드 활동 지역 시·군·구 코드(코드 목록의 DISTRICT), 여러 개 가능", example = "11440")
          @RequestParam(required = false)
          List<String> sigungu,
      @Parameter(description = "장르 코드, 여러 개 가능") @RequestParam(required = false)
          List<GenreCode> genre,
      @Parameter(description = "연주 기간 코드, 여러 개 가능. ANY가 있으면 조건 없음") @RequestParam(required = false)
          List<WantedCareerLevel> careerLevel,
      // offset((page-1)*size)이 int를 넘지 않게 2.5와 같은 상한을 둔다
      @Parameter(description = "페이지(1부터, 최대 10000)")
          @RequestParam(defaultValue = "1")
          @Max(value = 10000, message = "페이지는 10000 이하여야 합니다.")
          int page,
      @Parameter(description = "페이지 크기(최대 100)") @RequestParam(defaultValue = "10") int size) {
    return ApiResponse.success(
        recruitPostQueryService.searchBands(
            new BandSearchRequest(keyword, region, genre, careerLevel, sigungu),
            Math.max(page, 1),
            pageSize(size)));
  }

  @Operation(
      summary = "모집 공고 상세",
      description =
          "공연 정보, 모집 현황, 참여 밴드(주최 팀 + 합류한 팀, 라인업 순서)를 돌려준다. "
              + "마감된 공고도 열린다(status CLOSED, canInquire false).\n\n"
              + "- joinedTeamCount·recruitTeamCount: 둘 다 주최 팀 제외 (\"1/3팀 모집 완료\")\n"
              + "- teams[].setlist: 셋리스트 기능 전까지 항상 빈 목록\n"
              + "- 삭제된 밴드는 teams에서 빠진다(joinedTeamCount에는 센다)\n"
              + "- isMine: 내가 주최 밴드의 대표자인 공고(마감돼도 true)\n"
              + "- canInquire: 마감되지 않았고 내가 주최 밴드의 팀원이 아닐 때만 true\n\n"
              + "에러: RECRUIT_001(공고 없음, 삭제된 공고, 공연이 삭제된 공고)")
  @GetMapping("/recruit-posts/{recruitPostId}")
  public ApiResponse<RecruitPostDetailResponse> getDetail(
      @Parameter(description = "모집 공고 ID") @PathVariable Long recruitPostId,
      @AuthenticationPrincipal Long userId) {
    return ApiResponse.success(recruitPostQueryService.getDetail(recruitPostId, userId));
  }

  @Operation(
      summary = "모집 공고 작성",
      description =
          "공연의 모집 공고를 작성한다. 공연당 하나. 공고를 지운 공연에는 새 공고로 다시 쓸 수 있다.\n\n"
              + "에러: COMMON_004(필수값·500자), COMMON_001(목록에 없는 코드), "
              + "RECRUIT_003(마감일이 오늘 이전), CONCERT_001(공연 없음), RECRUIT_006(이미 지난 공연), "
              + "RECRUIT_005(마감일이 공연 날짜보다 늦음), "
              + "RECRUIT_002(삭제하지 않은 공고가 이미 있음), MODERATION_001(금지어 포함)\n\n"
              + "**주최 대표자만 할 수 있다: AUTH_005(주최 대표자가 아님)**")
  @PostMapping("/concerts/{concertId}/recruit-posts")
  @ResponseStatus(HttpStatus.CREATED)
  public ApiResponse<RecruitPostCreateResponse> create(
      @Parameter(description = "공연 ID") @PathVariable Long concertId,
      @AuthenticationPrincipal Long userId,
      @RequestBody @Valid RecruitPostRequest request) {
    // 본문 status는 ApiResponseStatusAdvice가 201로 맞춘다
    return ApiResponse.success(recruitPostService.create(concertId, userId, request));
  }

  @Operation(
      summary = "모집 공고 수정",
      description =
          "공고 내용을 전체 교체(PUT)한다. 본문은 작성과 같다.\n\n"
              + "에러: COMMON_004(필수값·500자, 숫자가 아닌 공고 ID), COMMON_001(목록에 없는 코드), "
              + "RECRUIT_003(마감일이 오늘 이전), RECRUIT_001(공고 없음, 공고·공연 삭제 포함), "
              + "RECRUIT_004(이미 마감된 공고: 직접 마감, 마감일 지남 모두), "
              + "RECRUIT_005(마감일이 공연 날짜보다 늦음), MODERATION_001(금지어 포함)\n\n"
              + "**주최 대표자만 할 수 있다: AUTH_005(주최 대표자가 아님)**")
  @PutMapping("/recruit-posts/{recruitPostId}")
  public ApiResponse<Map<String, Object>> update(
      @Parameter(description = "모집 공고 ID") @PathVariable Long recruitPostId,
      @AuthenticationPrincipal Long userId,
      @RequestBody @Valid RecruitPostRequest request) {
    recruitPostService.update(recruitPostId, userId, request);
    return ApiResponse.success();
  }

  @Operation(
      summary = "모집 마감",
      description =
          "공고를 직접 마감한다. 다시 여는 기능은 없다.\n\n"
              + "에러: RECRUIT_001(공고 없음, 공고·공연 삭제 포함), RECRUIT_004(이미 마감된 공고, 마감일 지남 포함)\n\n"
              + "**주최 대표자만 할 수 있다: AUTH_005(주최 대표자가 아님)**")
  @PostMapping("/recruit-posts/{recruitPostId}/close")
  public ApiResponse<Map<String, Object>> close(
      @Parameter(description = "모집 공고 ID") @PathVariable Long recruitPostId,
      @AuthenticationPrincipal Long userId) {
    recruitPostService.close(recruitPostId, userId);
    return ApiResponse.success();
  }

  @Operation(
      summary = "모집 공고 삭제",
      description =
          "공고를 삭제한다. 마감된 공고도 지울 수 있다. 공고를 지운 공연에는 새 공고로 다시 쓸 수 있다.\n\n"
              + "에러: RECRUIT_001(공고 없음, 이미 삭제·공연 삭제 포함)\n\n"
              + "**주최 대표자만 할 수 있다: AUTH_005(주최 대표자가 아님)**")
  @DeleteMapping("/recruit-posts/{recruitPostId}")
  public ApiResponse<Map<String, Object>> delete(
      @Parameter(description = "모집 공고 ID") @PathVariable Long recruitPostId,
      @AuthenticationPrincipal Long userId) {
    recruitPostService.delete(recruitPostId, userId);
    return ApiResponse.success();
  }
}
