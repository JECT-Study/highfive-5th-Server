package com.ject.highfive.concert.controller;

import com.ject.highfive.concert.dto.ConcertCreateRequest;
import com.ject.highfive.concert.dto.ConcertCreateResponse;
import com.ject.highfive.concert.dto.ConcertDetailResponse;
import com.ject.highfive.concert.dto.ConcertUpdateRequest;
import com.ject.highfive.concert.dto.LineupReorderRequest;
import com.ject.highfive.concert.dto.LineupResponse;
import com.ject.highfive.concert.service.ConcertQueryService;
import com.ject.highfive.concert.service.ConcertService;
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
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "합동공연", description = "합동공연 생성·조회·수정")
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/concerts")
public class ConcertController {

  private final ConcertService concertService;
  private final ConcertQueryService concertQueryService;

  @Operation(
      summary = "합동공연 생성",
      description =
          "밴드 대표자가 합동공연을 만든다. 요청한 밴드가 주최 팀(첫 참여 팀)이 된다.\n\n"
              + "에러: COMMON_004(필수값·길이·장르 null 원소, 장르 기타(ETC)의 직접 입력 값 누락·형식), "
              + "COMMON_001(JSON을 읽지 못함: 날짜·시간 형식, 숫자 범위, 목록에 없는 코드), "
              + "CONCERT_010(시작·종료 시간 중 하나만), CONCERT_002(공연 날짜가 오늘 이전), "
              + "MODERATION_001(제목에 금지어 포함)\n\n"
              + "**요청한 bandId의 대표자만 만들 수 있다: AUTH_005(밴드 대표자가 아님)**")
  @PostMapping
  @ResponseStatus(HttpStatus.CREATED)
  public ApiResponse<ConcertCreateResponse> create(
      @AuthenticationPrincipal Long userId, @RequestBody @Valid ConcertCreateRequest request) {
    // 본문 status는 ApiResponseStatusAdvice가 201로 맞춘다
    return ApiResponse.success(concertService.create(userId, request));
  }

  @Operation(
      summary = "합동공연 페이지 조회(정보 탭)",
      description =
          "참여 팀 멤버가 합동공연 페이지에 들어올 때 부른다. 상단 정보, 내 밴드, 모집 현황 카드를 한 번에 준다. "
              + "라인업은 별도 API다.\n\n"
              + "에러: CONCERT_001(공연 없음), AUTH_005(참여 팀 멤버가 아님), COMMON_004(숫자가 아닌 공연 ID)\n\n"
              + "myPermissions: isHostLeader는 주최 밴드의 대표자인지, isTeamLeader는 myBandIds 중 한 곳이라도 "
              + "대표자인지다(어느 밴드인지는 주지 않는다). 주최 대표자는 둘 다 true이고, 공연이 끝나도 역할대로 준다.\n\n"
              + "**아직 채우지 않는 값: recruitment.newInquiryCount는 항상 0(문의 채팅 확정 전)**")
  @GetMapping("/{concertId}")
  public ApiResponse<ConcertDetailResponse> get(
      @Parameter(description = "공연 ID") @PathVariable Long concertId,
      @AuthenticationPrincipal Long userId) {
    return ApiResponse.success(concertQueryService.getDetail(concertId, userId));
  }

  @Operation(
      summary = "라인업 조회",
      description =
          "참여 팀 멤버가 정보 탭의 라인업 카드를 열 때 부른다. 참여 팀을 공연 순서대로, 팀마다 밴드 정보와 "
              + "셋리스트 미리보기(앞 3곡)·전체 곡 수를 주고, 아직 모집 중인 자리 수를 준다. "
              + "곡 전체는 셋리스트 조회 API가 따로 준다.\n\n"
              + "에러: CONCERT_001(공연 없음), AUTH_005(참여 팀 멤버가 아님), COMMON_004(숫자가 아닌 공연 ID)\n\n"
              + "밴드 장르 \"기타\"(ETC)의 직접 입력 값은 band.genreCustomName으로 준다(없으면 null).")
  @GetMapping("/{concertId}/lineup")
  public ApiResponse<LineupResponse> getLineup(
      @Parameter(description = "공연 ID") @PathVariable Long concertId,
      @AuthenticationPrincipal Long userId) {
    return ApiResponse.success(concertQueryService.getLineup(concertId, userId));
  }

  @Operation(
      summary = "공연 기본 정보 수정",
      description =
          "참여 팀 멤버가 공연 정보를 전체 교체(PUT)한다. 보내지 않은 선택 값은 미정(null)이 된다. "
              + "수정 화면을 열 때 받은 version을 함께 보낸다.\n\n"
              + "에러: COMMON_004(필수값·길이·장르 null 원소·장르 기타(ETC)의 직접 입력 값 누락·형식·version 누락, "
              + "숫자가 아닌 공연 ID), "
              + "COMMON_001(JSON을 읽지 못함: 날짜·시간 형식, 숫자 범위, 목록에 없는 코드), "
              + "CONCERT_010(시작·종료 시간 중 하나만), CONCERT_001(공연 없음), "
              + "CONCERT_017(끝난 공연은 날짜를 그대로 두어도 수정할 수 없음), "
              + "CONCERT_012(다른 멤버가 먼저 수정함, 다시 불러온 뒤 수정), "
              + "CONCERT_002(공연 날짜를 오늘 이전으로 바꿈), "
              + "CONCERT_011(공연 날짜가 진행 중인 모집 공고 마감일보다 빠름), "
              + "CONCERT_003(모집 팀 수가 주최 팀을 뺀 합류 팀 수보다 적음), "
              + "AUTH_005(참여 팀 멤버가 아님), MODERATION_001(제목에 금지어 포함)")
  @PutMapping("/{concertId}")
  public ApiResponse<Map<String, Object>> update(
      @Parameter(description = "공연 ID") @PathVariable Long concertId,
      @AuthenticationPrincipal Long userId,
      @RequestBody @Valid ConcertUpdateRequest request) {
    concertService.update(concertId, userId, request);
    return ApiResponse.success();
  }

  @Operation(
      summary = "라인업 공연 순서 변경",
      description =
          "참여 팀 멤버가 라인업 카드를 끌어 놓은 결과를 보낸다. 지금 참여 중인 밴드 전부(주최 팀 포함)를 "
              + "새 공연 순서대로 보내면 서버가 1부터 번호를 다시 매긴다. 참여 중인 밴드는 라인업 조회가 "
              + "보여 주는 밴드와 같다(삭제된 밴드의 팀 제외).\n\n"
              + "에러: COMMON_004(bandIds 없음·빈 목록·null 원소·같은 밴드 중복, 숫자가 아닌 공연 ID), "
              + "CONCERT_001(공연 없음), AUTH_005(참여 팀 멤버가 아님), CONCERT_017(끝난 공연), "
              + "CONCERT_014(보낸 목록이 참여 중인 밴드와 다름. 라인업 조회를 다시 부른 뒤 바꾼다)")
  @PutMapping("/{concertId}/lineup")
  public ApiResponse<Map<String, Object>> reorderLineup(
      @Parameter(description = "공연 ID") @PathVariable Long concertId,
      @AuthenticationPrincipal Long userId,
      @RequestBody @Valid LineupReorderRequest request) {
    concertService.reorderLineup(concertId, userId, request);
    return ApiResponse.success();
  }

  @Operation(
      summary = "합동공연 삭제",
      description =
          "주최 대표자가 공연을 삭제한다. 공연에만 삭제 시각을 기록하고 딸린 모집 공고·피드·일정·라인업은 "
              + "지우지 않으며, 공연이 삭제되면 조회에서 빠진다. 티켓 판매가 시작된 공연(status가 "
              + "PREPARING이 아님)은 삭제할 수 없다.\n\n"
              + "에러: COMMON_004(숫자가 아닌 공연 ID), CONCERT_001(공연 없음), AUTH_005(주최 대표자가 아님), "
              + "CONCERT_009(티켓 판매가 시작된 공연)\n\n"
              + "삭제하면 참여 팀 멤버 전원에게(삭제한 사람 제외) 삭제 알림이 간다.")
  @DeleteMapping("/{concertId}")
  public ApiResponse<Map<String, Object>> delete(
      @Parameter(description = "공연 ID") @PathVariable Long concertId,
      @AuthenticationPrincipal Long userId) {
    concertService.delete(concertId, userId);
    return ApiResponse.success();
  }

  @Operation(
      summary = "참여 밴드 빼기",
      description =
          "주최 대표자가 참여 팀을 합동공연에서 뺀다. 기록은 지우지 않고 참여 상태만 바꾸므로 합류 팀 수는 "
              + "1 줄고, 공연 채팅방 참여 밴드에서도 다음 요청부터 빠진다.\n\n"
              + "에러: COMMON_004(숫자가 아닌 ID), CONCERT_001(공연 없음), AUTH_005(주최 대표자가 아님), "
              + "CONCERT_008(주최 팀은 뺄 수 없음), CONCERT_007(이 공연에 참여 중인 밴드가 아님), "
              + "CONCERT_017(끝난 공연)\n\n"
              + "**아직 하지 않는 일: 밴드 대표자 알림, 실시간 채팅 구독 차단(JECT-303)**")
  @DeleteMapping("/{concertId}/teams/{bandId}")
  public ApiResponse<Map<String, Object>> removeTeam(
      @Parameter(description = "공연 ID") @PathVariable Long concertId,
      @Parameter(description = "뺄 밴드 ID") @PathVariable Long bandId,
      @AuthenticationPrincipal Long userId) {
    concertService.removeTeam(concertId, bandId, userId);
    return ApiResponse.success();
  }
}
