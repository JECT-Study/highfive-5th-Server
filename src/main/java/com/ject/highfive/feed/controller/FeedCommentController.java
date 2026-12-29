package com.ject.highfive.feed.controller;

import com.ject.highfive.feed.dto.FeedCommentCreateRequest;
import com.ject.highfive.feed.dto.FeedCommentCreateResponse;
import com.ject.highfive.feed.dto.FeedCommentResponse;
import com.ject.highfive.feed.service.FeedCommentService;
import com.ject.highfive.global.common.response.ApiResponse;
import com.ject.highfive.global.common.response.PageResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "피드 댓글", description = "피드 댓글 목록·작성·삭제 (수정은 없음)")
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/feeds/{feedId}/comments")
public class FeedCommentController {

  private static final int DEFAULT_PAGE_SIZE = 10;
  private static final int MAX_PAGE_SIZE = 100;

  private final FeedCommentService commentService;

  @Operation(
      summary = "댓글 목록",
      description =
          "글의 댓글을 오래된순으로 페이지 단위로 본다. 참여 팀 멤버만, TEAM 글은 공개 대상 밴드의 멤버만 볼 수 있다.\n\n"
              + "- page는 1부터(1보다 작으면 1)·최대 10000, size 기본 10·최대 100(넘으면 100)\n"
              + "- 탈퇴한 작성자의 닉네임은 \"탈퇴한 사용자\", 프로필 이미지는 null\n\n"
              + "에러: COMMON_004(10000 넘는 page, 숫자가 아닌 값), CONCERT_004(글 없음), "
              + "CONCERT_001(공연 없음·삭제됨), AUTH_005(참여 팀 멤버가 아님, TEAM 글의 공개 대상이 아님)")
  @GetMapping
  public ApiResponse<PageResponse<FeedCommentResponse>> list(
      @Parameter(description = "글 ID") @PathVariable Long feedId,
      // offset((page-1)*size)이 int를 넘으면 Spring Data가 예외를 던져 500이 나므로 상한을 둔다
      @Parameter(description = "페이지(1부터, 최대 10000)")
          @RequestParam(defaultValue = "1")
          @Max(value = 10000, message = "페이지는 10000 이하여야 합니다.")
          int page,
      @Parameter(description = "페이지 크기(최대 100)") @RequestParam(defaultValue = "10") int size,
      @AuthenticationPrincipal Long userId) {
    return ApiResponse.success(
        commentService.list(feedId, userId, Math.max(page, 1), pageSize(size)));
  }

  @Operation(
      summary = "댓글 작성",
      description =
          "글에 댓글을 단다(최대 1000자). 목록과 같은 권한이다.\n\n"
              + "에러: COMMON_004(본문 비어 있음·1000자 초과), CONCERT_004(글 없음), "
              + "CONCERT_001(공연 없음·삭제됨), AUTH_005(참여 팀 멤버가 아님, TEAM 글의 공개 대상이 아님), "
              + "CONCERT_017(끝난 공연), MODERATION_001(본문에 금지어)")
  @PostMapping
  @ResponseStatus(HttpStatus.CREATED)
  public ApiResponse<FeedCommentCreateResponse> create(
      @Parameter(description = "글 ID") @PathVariable Long feedId,
      @AuthenticationPrincipal Long userId,
      @RequestBody @Valid FeedCommentCreateRequest request) {
    // 본문 status는 ApiResponseStatusAdvice가 201로 맞춘다
    return ApiResponse.success(commentService.create(feedId, userId, request));
  }

  @Operation(
      summary = "댓글 삭제",
      description =
          "댓글 작성자가 자기 댓글을 지운다. 영구 삭제이고 팀을 나간 뒤에도 지울 수 있다.\n\n"
              + "에러: CONCERT_004(글 없음), CONCERT_001(공연 없음·삭제됨), "
              + "CONCERT_005(댓글 없음, 다른 글의 댓글), AUTH_005(작성자가 아님)")
  @DeleteMapping("/{commentId}")
  public ApiResponse<Map<String, Object>> delete(
      @Parameter(description = "글 ID") @PathVariable Long feedId,
      @Parameter(description = "댓글 ID") @PathVariable Long commentId,
      @AuthenticationPrincipal Long userId) {
    commentService.delete(feedId, commentId, userId);
    return ApiResponse.success();
  }

  // 컨벤션의 페이징 규칙(size 기본 10, 최대 100)을 이 API에서 맞춘다. 전역 설정은 팀이 정할 때
  private static int pageSize(int size) {
    if (size < 1) {
      return DEFAULT_PAGE_SIZE;
    }
    return Math.min(size, MAX_PAGE_SIZE);
  }
}
