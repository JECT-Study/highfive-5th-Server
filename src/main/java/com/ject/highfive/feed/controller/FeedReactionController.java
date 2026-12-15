package com.ject.highfive.feed.controller;

import com.ject.highfive.feed.dto.FeedReactionResponse;
import com.ject.highfive.feed.service.FeedReactionService;
import com.ject.highfive.global.common.response.ApiResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "피드 반응", description = "피드 하트 누르기·취소")
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/feeds/{feedId}/reaction")
public class FeedReactionController {

  private final FeedReactionService reactionService;

  @Operation(
      summary = "하트 누르기",
      description =
          "글에 하트를 누른다. 1인 1회이고 이미 눌렀어도 200이다(멱등). 응답은 누른 뒤의 하트 수.\n\n"
              + "에러: CONCERT_004(글 없음), CONCERT_001(공연 없음·삭제됨), "
              + "AUTH_005(참여 팀 멤버가 아님, TEAM 글의 공개 대상이 아님), "
              + "CONCERT_017(끝난 공연, 취소는 끝난 공연에서도 된다)")
  @PutMapping
  public ApiResponse<FeedReactionResponse> react(
      @Parameter(description = "글 ID") @PathVariable Long feedId,
      @AuthenticationPrincipal Long userId) {
    return ApiResponse.success(reactionService.react(feedId, userId));
  }

  @Operation(
      summary = "하트 취소",
      description =
          "누른 하트를 취소한다. 누르지 않은 상태에서도 200이다(멱등). 응답은 취소한 뒤의 하트 수.\n\n"
              + "에러: PUT과 같다. 단 끝난 공연(CONCERT_017)에서도 취소할 수 있다")
  @DeleteMapping
  public ApiResponse<FeedReactionResponse> cancel(
      @Parameter(description = "글 ID") @PathVariable Long feedId,
      @AuthenticationPrincipal Long userId) {
    return ApiResponse.success(reactionService.cancel(feedId, userId));
  }
}
