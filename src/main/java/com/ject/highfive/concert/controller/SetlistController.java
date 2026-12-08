package com.ject.highfive.concert.controller;

import com.ject.highfive.concert.dto.SetlistResponse;
import com.ject.highfive.concert.dto.SetlistSaveRequest;
import com.ject.highfive.concert.service.SetlistService;
import com.ject.highfive.global.common.response.ApiResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "셋리스트", description = "팀별 셋리스트 조회·저장")
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/concerts/{concertId}/teams/{bandId}/setlist")
public class SetlistController {

  private final SetlistService setlistService;

  @Operation(
      summary = "셋리스트 조회",
      description =
          "참여 팀 멤버가 라인업 카드를 눌러 셋리스트 화면을 열 때 부른다. 다른 팀 셋리스트도 볼 수 있고, "
              + "canEdit은 내가 그 밴드의 멤버이고 공연이 끝나지 않았을 때만 true다. "
              + "곡은 순서대로, 없으면 빈 배열이다. "
              + "공연이 끝나면 SEARCHED 곡이 지워져 ORIGINAL만 남는다(D19).\n\n"
              + "에러: CONCERT_001(공연 없음), AUTH_005(참여 팀 멤버가 아님), "
              + "CONCERT_007(이 공연에 참여 중인 밴드가 아님), COMMON_004(숫자가 아닌 ID)")
  @GetMapping
  public ApiResponse<SetlistResponse> get(
      @Parameter(description = "공연 ID") @PathVariable Long concertId,
      @Parameter(description = "셋리스트 주인 밴드 ID") @PathVariable Long bandId,
      @AuthenticationPrincipal Long userId) {
    return ApiResponse.success(setlistService.get(concertId, bandId, userId));
  }

  @Operation(
      summary = "셋리스트 저장",
      description =
          "편집 화면의 \"완료\"에서 곡 목록 전체를 보내 통째로 바꾼다. 배열 순서가 곡 순서이고 빈 배열이면 "
              + "셋리스트를 비운다. 그 밴드의 멤버만 저장할 수 있다. 같은 팀을 동시에 저장하면 나중 것이 남는다.\n\n"
              + "에러: COMMON_004(필수값·글자 수·곡 수 초과, ORIGINAL의 trackId·albumImageUrl, "
              + "ORIGINAL 제목·아티스트의 이모지·줄바꿈, 곡 길이 1 미만), COMMON_001(JSON을 읽지 못함·"
              + "목록에 없는 type), CONCERT_001(공연 없음), CONCERT_007(이 공연에 참여 중인 밴드가 아님), "
              + "AUTH_005(그 밴드의 멤버가 아님), "
              + "CONCERT_016(끝난 공연의 셋리스트는 수정할 수 없음. 공연 다음 날 0시부터)")
  @PutMapping
  public ApiResponse<Map<String, Object>> replace(
      @Parameter(description = "공연 ID") @PathVariable Long concertId,
      @Parameter(description = "셋리스트 주인 밴드 ID") @PathVariable Long bandId,
      @AuthenticationPrincipal Long userId,
      @RequestBody @Valid SetlistSaveRequest request) {
    setlistService.replace(concertId, bandId, userId, request);
    return ApiResponse.success();
  }
}
