package com.ject.highfive.band.controller;

import com.ject.highfive.band.dto.BandLeaderDelegateRequest;
import com.ject.highfive.band.dto.BandProfileResponse;
import com.ject.highfive.band.service.BandTeamService;
import com.ject.highfive.global.common.response.ApiResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "밴드", description = "밴드 생성·방 코드 합류·내 밴드·밴드 프로필 조회·수정·팀원 관리")
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/bands/{bandId}")
public class BandTeamController {

  private final BandTeamService bandTeamService;

  @Operation(
      summary = "대표자 위임",
      description =
          "대표자가 팀원 1명에게 대표자를 넘긴다. 지금 대표자는 팀원이 되고 되돌릴 수 없다. "
              + "그 밴드가 주최한 공연의 주최 대표자 권한과 채팅 입력 권한도 새 대표자에게 넘어간다. "
              + "응답은 바뀐 밴드 프로필(조회와 같은 형태).\n\n"
              + "에러: AUTH_005(대표자가 아님, 403), BAND_004(없는·삭제된 밴드, 404), "
              + "BAND_005(대상이 이 밴드의 팀원이 아님, 404), BAND_006(자기 자신, 400), COMMON_004(userId 누락)")
  @PutMapping("/leader")
  public ApiResponse<BandProfileResponse> delegateLeader(
      @AuthenticationPrincipal Long userId,
      @PathVariable Long bandId,
      @RequestBody @Valid BandLeaderDelegateRequest request) {
    return ApiResponse.success(bandTeamService.delegateLeader(userId, bandId, request.userId()));
  }

  @Operation(
      summary = "팀원 내보내기",
      description =
          "대표자가 팀원을 밴드에서 내보낸다. 내보낸 팀원은 밴드와 그 밴드가 참여 중인 공연에서 빠지고, "
              + "다시 들어오려면 방 코드로 합류한다. 대표자 자신은 내보낼 수 없다(먼저 위임). "
              + "응답은 바뀐 밴드 프로필(조회와 같은 형태).\n\n"
              + "에러: AUTH_005(대표자가 아님, 403), BAND_004(없는·삭제된 밴드, 404), "
              + "BAND_005(대상이 이 밴드의 팀원이 아님, 404), BAND_006(자기 자신, 400)")
  @DeleteMapping("/members/{memberUserId}")
  public ApiResponse<BandProfileResponse> removeMember(
      @AuthenticationPrincipal Long userId,
      @PathVariable Long bandId,
      @PathVariable Long memberUserId) {
    return ApiResponse.success(bandTeamService.removeMember(userId, bandId, memberUserId));
  }
}
