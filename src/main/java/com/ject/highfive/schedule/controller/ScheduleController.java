package com.ject.highfive.schedule.controller;

import com.ject.highfive.feed.entity.FeedScope;
import com.ject.highfive.global.common.response.ApiResponse;
import com.ject.highfive.schedule.dto.ScheduleCreateResponse;
import com.ject.highfive.schedule.dto.ScheduleMonthResponse;
import com.ject.highfive.schedule.dto.ScheduleResponse;
import com.ject.highfive.schedule.dto.ScheduleWriteRequest;
import com.ject.highfive.schedule.service.ScheduleService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.time.YearMonth;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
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

// 월간 조회·등록은 공연 아래(/concerts/{concertId}/schedules), 이미 만든 일정은 scheduleId만으로 다룬다 (API 명세 5.1~5.5)
@Tag(name = "일정", description = "일정 월간 조회·등록·상세·수정·삭제")
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1")
public class ScheduleController {

  private final ScheduleService scheduleService;

  @Operation(
      summary = "월간 일정 조회",
      description =
          "참여 팀 멤버가 그 달의 일정을 본다. 전체 공개 일정과 내 밴드가 공개 대상인 일정이 나온다. "
              + "월 단위라 페이징이 없고 일정이 없으면 빈 목록이다.\n\n"
              + "- yearMonth: yyyy-MM 형식(필수)\n"
              + "- scope: ALL(기본, 전체 공개 + 우리 팀 일정), TEAM(내가 속한 모든 밴드의 일정만)\n"
              + "- 정렬: 날짜, 시작 시간(없으면 그 날의 맨 앞), 등록 순\n"
              + "- performDate·startTime은 캘린더에 공연 날짜를 표시하는 공연 값(미정이면 null)\n\n"
              + "에러: COMMON_004(yearMonth 누락·형식 오류, 잘못된 scope), CONCERT_001(공연 없음·삭제됨), "
              + "AUTH_005(참여 팀 멤버가 아님)")
  @GetMapping("/concerts/{concertId}/schedules")
  public ApiResponse<ScheduleMonthResponse> month(
      @Parameter(description = "공연 ID") @PathVariable Long concertId,
      @Parameter(description = "조회할 달 (yyyy-MM)", example = "2026-12")
          @RequestParam
          @DateTimeFormat(pattern = "yyyy-MM")
          YearMonth yearMonth,
      @Parameter(description = "ALL / TEAM") @RequestParam(defaultValue = "ALL") FeedScope scope,
      @AuthenticationPrincipal Long userId) {
    return ApiResponse.success(scheduleService.month(concertId, userId, yearMonth, scope));
  }

  @Operation(
      summary = "일정 등록",
      description =
          "참여 팀 멤버가 일정을 등록한다. 공개 범위는 ALL(전체 참여 팀) 또는 TEAM(고른 내 밴드만)이다. "
              + "ALL이면 bandIds를 보내도 무시하고 서버가 내 참여 밴드 전부로 채운다. "
              + "날짜는 오늘 이후만 등록할 수 있다(오늘 포함).\n\n"
              + "에러: COMMON_004(필수값·길이, TEAM인데 bandIds 없음, 종료만 있거나 종료가 시작보다 빠름), "
              + "CONCERT_015(날짜가 오늘 이전), CONCERT_001(공연 없음), CONCERT_017(끝난 공연), "
              + "AUTH_005(참여 팀 멤버가 아님, TEAM에 내 밴드가 아닌 id)")
  @PostMapping("/concerts/{concertId}/schedules")
  @ResponseStatus(HttpStatus.CREATED)
  public ApiResponse<ScheduleCreateResponse> create(
      @Parameter(description = "공연 ID") @PathVariable Long concertId,
      @AuthenticationPrincipal Long userId,
      @RequestBody @Valid ScheduleWriteRequest request) {
    // 본문 status는 ApiResponseStatusAdvice가 201로 맞춘다
    return ApiResponse.success(scheduleService.create(concertId, userId, request));
  }

  @Operation(
      summary = "일정 상세",
      description =
          "일정 한 건. 월간 조회의 일정 항목과 같은 모양이다. 참여 팀 멤버만, TEAM 일정은 공개 대상 밴드의 멤버만 본다.\n\n"
              + "에러: CONCERT_006(일정 없음), CONCERT_001(공연 없음·삭제됨), "
              + "AUTH_005(참여 팀 멤버가 아님, TEAM 일정의 공개 대상이 아님)")
  @GetMapping("/schedules/{scheduleId}")
  public ApiResponse<ScheduleResponse> detail(
      @Parameter(description = "일정 ID") @PathVariable Long scheduleId,
      @AuthenticationPrincipal Long userId) {
    return ApiResponse.success(scheduleService.detail(scheduleId, userId));
  }

  @Operation(
      summary = "일정 수정",
      description =
          "등록한 본인이 일정을 고친다. 본문은 등록과 같고 전체 교체다(안 보낸 시간·장소·메모는 지워진다). "
              + "이미 지난 날짜의 일정도 고칠 수 있고 날짜는 검사하지 않는다.\n\n"
              + "에러: COMMON_004(검증 실패), CONCERT_006(일정 없음), CONCERT_001(공연 없음·삭제됨), "
              + "CONCERT_017(끝난 공연), AUTH_005(등록한 본인이 아님, 지금은 참여 팀 멤버가 아님, TEAM에 내 밴드가 아닌 id)")
  @PutMapping("/schedules/{scheduleId}")
  public ApiResponse<Map<String, Object>> update(
      @Parameter(description = "일정 ID") @PathVariable Long scheduleId,
      @AuthenticationPrincipal Long userId,
      @RequestBody @Valid ScheduleWriteRequest request) {
    scheduleService.update(scheduleId, userId, request);
    return ApiResponse.success();
  }

  @Operation(
      summary = "일정 삭제",
      description =
          "등록한 본인이 일정을 지운다. 영구 삭제이고 딸린 밴드 정보도 함께 지워진다. "
              + "팀을 나간 뒤에도 자기 일정은 지울 수 있다.\n\n"
              + "에러: CONCERT_006(일정 없음), CONCERT_001(공연 없음·삭제됨), AUTH_005(등록한 본인이 아님)")
  @DeleteMapping("/schedules/{scheduleId}")
  public ApiResponse<Map<String, Object>> delete(
      @Parameter(description = "일정 ID") @PathVariable Long scheduleId,
      @AuthenticationPrincipal Long userId) {
    scheduleService.delete(scheduleId, userId);
    return ApiResponse.success();
  }
}
