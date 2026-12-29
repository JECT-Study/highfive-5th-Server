package com.ject.highfive.feed.controller;

import com.ject.highfive.feed.dto.FeedCreateResponse;
import com.ject.highfive.feed.dto.FeedWriteRequest;
import com.ject.highfive.feed.service.FeedService;
import com.ject.highfive.global.common.response.ApiResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

// 작성은 공연 아래(/concerts/{concertId}/feeds), 이미 만든 글은 feedId만으로 다룬다 (API 명세 4.1·4.5·4.6)
@Tag(name = "피드", description = "피드 글 작성·수정·삭제")
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1")
public class FeedController {

  private final FeedService feedService;

  @Operation(
      summary = "피드 글 작성",
      description =
          "참여 팀 멤버가 합동공연 피드에 글을 쓴다. 공개 범위는 ALL(전체 참여 팀) 또는 TEAM(고른 내 밴드만)이다. "
              + "ALL이면 bandIds를 보내도 무시하고 서버가 내 참여 밴드 전부로 채운다. "
              + "사진·파일은 업로드 URL 발급 API(POST /api/v1/uploads/presigned-url)가 준 fileKey로 받는다. "
              + "사진(imageFileKeys, 최대 10장)은 용도 FEED_IMAGE, "
              + "첨부(attachments, 최대 5개)는 용도 FEED_FILE로 올린 키만 쓸 수 있다.\n\n"
              + "에러: COMMON_004(필수값·길이·개수, TEAM인데 bandIds 없음, 다른 용도로 올린 fileKey), "
              + "CONCERT_001(공연 없음), CONCERT_017(끝난 공연), "
              + "AUTH_005(참여 팀 멤버가 아님, TEAM에 내 밴드가 아닌 id), MODERATION_001(제목·본문에 금지어)")
  @PostMapping("/concerts/{concertId}/feeds")
  @ResponseStatus(HttpStatus.CREATED)
  public ApiResponse<FeedCreateResponse> create(
      @Parameter(description = "공연 ID") @PathVariable Long concertId,
      @AuthenticationPrincipal Long userId,
      @RequestBody @Valid FeedWriteRequest request) {
    // 본문 status는 ApiResponseStatusAdvice가 201로 맞춘다
    return ApiResponse.success(feedService.create(concertId, userId, request));
  }

  @Operation(
      summary = "피드 글 수정",
      description =
          "작성자가 글을 고친다. 본문은 작성과 같고 전체 교체다. 유지할 사진·첨부도 fileKey를 다시 보낸다. "
              + "fileKey 규칙은 작성과 같다.\n\n"
              + "에러: COMMON_004(검증 실패, 다른 용도로 올린 fileKey), "
              + "CONCERT_004(글 없음), CONCERT_001(공연 없음·삭제됨), CONCERT_017(끝난 공연), "
              + "AUTH_005(작성자가 아님, 지금은 참여 팀 멤버가 아님, TEAM에 내 밴드가 아닌 id), "
              + "MODERATION_001(제목·본문에 금지어)")
  @PutMapping("/feeds/{feedId}")
  public ApiResponse<Map<String, Object>> update(
      @Parameter(description = "글 ID") @PathVariable Long feedId,
      @AuthenticationPrincipal Long userId,
      @RequestBody @Valid FeedWriteRequest request) {
    feedService.update(feedId, userId, request);
    return ApiResponse.success();
  }

  @Operation(
      summary = "피드 글 삭제",
      description =
          "작성자가 글을 지운다. 영구 삭제이고 딸린 첨부·링크·밴드 정보도 함께 지워진다. "
              + "팀을 나간 뒤에도 자기 글은 지울 수 있다.\n\n"
              + "에러: CONCERT_004(글 없음), CONCERT_001(공연 없음·삭제됨), AUTH_005(작성자가 아님)")
  @DeleteMapping("/feeds/{feedId}")
  public ApiResponse<Map<String, Object>> delete(
      @Parameter(description = "글 ID") @PathVariable Long feedId,
      @AuthenticationPrincipal Long userId) {
    feedService.delete(feedId, userId);
    return ApiResponse.success();
  }
}
