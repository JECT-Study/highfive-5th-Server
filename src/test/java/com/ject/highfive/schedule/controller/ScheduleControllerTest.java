package com.ject.highfive.schedule.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.willThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.ject.highfive.concert.exception.ConcertErrorCode;
import com.ject.highfive.feed.dto.FeedAuthorResponse;
import com.ject.highfive.feed.dto.FeedBandResponse;
import com.ject.highfive.feed.entity.FeedScope;
import com.ject.highfive.feed.entity.FeedVisibility;
import com.ject.highfive.global.exception.AuthErrorCode;
import com.ject.highfive.global.exception.BusinessException;
import com.ject.highfive.global.security.jwt.JwtTokenProvider;
import com.ject.highfive.schedule.dto.ScheduleCreateResponse;
import com.ject.highfive.schedule.dto.ScheduleMonthResponse;
import com.ject.highfive.schedule.dto.ScheduleResponse;
import com.ject.highfive.schedule.dto.ScheduleWriteRequest;
import com.ject.highfive.schedule.entity.ScheduleKind;
import com.ject.highfive.schedule.service.ScheduleService;
import com.ject.highfive.support.WebMvcSecurityConfig;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.YearMonth;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

@WebMvcTest(controllers = ScheduleController.class)
@Import(WebMvcSecurityConfig.class)
class ScheduleControllerTest {

  private static final String CONCERT_URL = "/api/v1/concerts/12/schedules";
  private static final String SCHEDULE_URL = "/api/v1/schedules/40";

  private static final String VALID_BODY =
      """
      {
        "title": "1차 합주",
        "kind": "PRACTICE",
        "date": "2026-12-05",
        "visibility": "TEAM",
        "bandIds": [3, 4],
        "startTime": "14:00:00",
        "endTime": "17:00:00",
        "place": "합정 연습실",
        "description": "개인 이펙터 지참"
      }
      """;

  @Autowired MockMvc mockMvc;
  @Autowired JwtTokenProvider jwtTokenProvider;
  @MockitoBean ScheduleService scheduleService;

  private String bearer() {
    return "Bearer " + jwtTokenProvider.createAccessToken(7L);
  }

  private ResultActions postSchedule(String body) throws Exception {
    return mockMvc.perform(
        post(CONCERT_URL)
            .header(HttpHeaders.AUTHORIZATION, bearer())
            .contentType(MediaType.APPLICATION_JSON)
            .content(body));
  }

  private ResultActions putSchedule(String body) throws Exception {
    return mockMvc.perform(
        put(SCHEDULE_URL)
            .header(HttpHeaders.AUTHORIZATION, bearer())
            .contentType(MediaType.APPLICATION_JSON)
            .content(body));
  }

  private ResultActions getWithToken(String url) throws Exception {
    return mockMvc.perform(get(url).header(HttpHeaders.AUTHORIZATION, bearer()));
  }

  private static ScheduleResponse item() {
    return new ScheduleResponse(
        8L,
        "1차 합주",
        ScheduleKind.PRACTICE,
        LocalDate.of(2026, 12, 5),
        LocalTime.of(14, 0),
        LocalTime.of(17, 0),
        "합정 연습실",
        "개인 이펙터 지참",
        FeedVisibility.TEAM,
        List.of(new FeedBandResponse(3L, "새벽세시")),
        new FeedAuthorResponse(7L, "기타리스트", "https://img/7"),
        true);
  }

  // ---- 등록 ----

  @Test
  @DisplayName("등록에 성공하면 201과 scheduleId를 돌려주고, 경로의 공연 ID·토큰의 사용자 ID·본문을 서비스에 넘긴다")
  void createReturns201() throws Exception {
    given(scheduleService.create(eq(12L), eq(7L), any(ScheduleWriteRequest.class)))
        .willReturn(new ScheduleCreateResponse(8L));

    postSchedule(VALID_BODY)
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.status").value(201))
        .andExpect(jsonPath("$.code").value("COMMON_000"))
        .andExpect(jsonPath("$.data.scheduleId").value(8));

    ArgumentCaptor<ScheduleWriteRequest> captor =
        ArgumentCaptor.forClass(ScheduleWriteRequest.class);
    verify(scheduleService).create(eq(12L), eq(7L), captor.capture());
    assertThat(captor.getValue().kind()).isEqualTo(ScheduleKind.PRACTICE);
    assertThat(captor.getValue().date()).isEqualTo(LocalDate.of(2026, 12, 5));
    assertThat(captor.getValue().visibility()).isEqualTo(FeedVisibility.TEAM);
    assertThat(captor.getValue().bandIds()).containsExactly(3L, 4L);
    assertThat(captor.getValue().startTime()).isEqualTo(LocalTime.of(14, 0));
  }

  @Test
  @DisplayName("필수 4개(title, kind, date, visibility)만 보내도 201이다 (ALL이라 bandIds·시간·장소·메모 없음)")
  void createWithRequiredFieldsOnly() throws Exception {
    given(scheduleService.create(eq(12L), eq(7L), any(ScheduleWriteRequest.class)))
        .willReturn(new ScheduleCreateResponse(9L));

    postSchedule(
            """
            {"title": "회의", "kind": "MEETING", "date": "2026-12-06", "visibility": "ALL"}
            """)
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.data.scheduleId").value(9));
  }

  @Test
  @DisplayName("필수값이 모두 빠지면 400 COMMON_004와 네 필드의 오류를 돌려주고 서비스를 부르지 않는다")
  void createMissingRequiredFields() throws Exception {
    postSchedule("{}")
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("COMMON_004"))
        .andExpect(
            jsonPath("$.errors[*].field")
                .value(containsInAnyOrder("title", "kind", "date", "visibility")));
    verifyNoInteractions(scheduleService);
  }

  @Test
  @DisplayName("TEAM인데 bandIds가 없으면 bandIdsRequiredWhenTeam 오류다")
  void createTeamWithoutBandIds() throws Exception {
    postSchedule(
            """
            {"title": "합주", "kind": "PRACTICE", "date": "2026-12-06", "visibility": "TEAM"}
            """)
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("COMMON_004"))
        .andExpect(jsonPath("$.errors[0].field").value("bandIdsRequiredWhenTeam"));
    verifyNoInteractions(scheduleService);
  }

  @Test
  @DisplayName("종료만 있거나 종료가 시작보다 빠르면 timeRangeValid 오류이고, 시작=종료는 통과한다")
  void createTimeRange() throws Exception {
    String base =
        "\"title\": \"합주\", \"kind\": \"PRACTICE\", \"date\": \"2026-12-06\","
            + " \"visibility\": \"ALL\"";
    postSchedule("{" + base + ", \"endTime\": \"17:00:00\"}")
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.errors[0].field").value("timeRangeValid"));
    postSchedule("{" + base + ", \"startTime\": \"17:00:00\", \"endTime\": \"14:00:00\"}")
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.errors[0].field").value("timeRangeValid"));

    given(scheduleService.create(eq(12L), eq(7L), any(ScheduleWriteRequest.class)))
        .willReturn(new ScheduleCreateResponse(10L));
    postSchedule("{" + base + ", \"startTime\": \"14:00:00\", \"endTime\": \"14:00:00\"}")
        .andExpect(status().isCreated());
  }

  @Test
  @DisplayName("제목 101자·장소 201자·메모 201자는 각각 400 COMMON_004다")
  void createTooLong() throws Exception {
    String body =
        ("{\"title\": \"%s\", \"kind\": \"ETC\", \"date\": \"2026-12-06\","
                + " \"visibility\": \"ALL\", \"place\": \"%s\", \"description\": \"%s\"}")
            .formatted("가".repeat(101), "나".repeat(201), "다".repeat(201));
    postSchedule(body)
        .andExpect(status().isBadRequest())
        .andExpect(
            jsonPath("$.errors[*].field")
                .value(containsInAnyOrder("title", "place", "description")));
  }

  @Test
  @DisplayName("등록의 날짜가 오늘 이전이면 서비스가 던진 400 CONCERT_015를 그대로 돌려준다")
  void createPastDate() throws Exception {
    given(scheduleService.create(eq(12L), eq(7L), any(ScheduleWriteRequest.class)))
        .willThrow(new BusinessException(ConcertErrorCode.SCHEDULE_DATE_BEFORE_TODAY));

    postSchedule(VALID_BODY)
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("CONCERT_015"));
  }

  @Test
  @DisplayName("등록: 공연이 없으면 404 CONCERT_001, 참여 팀 멤버가 아니면 403 AUTH_005다")
  void createErrors() throws Exception {
    given(scheduleService.create(eq(12L), eq(7L), any(ScheduleWriteRequest.class)))
        .willThrow(new BusinessException(ConcertErrorCode.CONCERT_NOT_FOUND))
        .willThrow(new BusinessException(AuthErrorCode.FORBIDDEN));

    postSchedule(VALID_BODY)
        .andExpect(status().isNotFound())
        .andExpect(jsonPath("$.code").value("CONCERT_001"));
    postSchedule(VALID_BODY)
        .andExpect(status().isForbidden())
        .andExpect(jsonPath("$.code").value("AUTH_005"));
  }

  @Test
  @DisplayName("토큰이 없으면 401 AUTH_001이고 서비스를 부르지 않는다")
  void withoutTokenIs401() throws Exception {
    mockMvc
        .perform(post(CONCERT_URL).contentType(MediaType.APPLICATION_JSON).content(VALID_BODY))
        .andExpect(status().isUnauthorized())
        .andExpect(jsonPath("$.code").value("AUTH_001"));
    verifyNoInteractions(scheduleService);
  }

  // ---- 월간 조회 ----

  @Test
  @DisplayName("월간: 응답 모양(performDate, startTime, 일정 항목 필드)을 내려주고, 기본 scope=ALL을 넘긴다")
  void monthReturnsSchedules() throws Exception {
    given(scheduleService.month(12L, 7L, YearMonth.of(2026, 12), FeedScope.ALL))
        .willReturn(new ScheduleMonthResponse(LocalDate.of(2026, 12, 20), null, List.of(item())));

    getWithToken(CONCERT_URL + "?yearMonth=2026-12")
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.performDate").value("2026-12-20"))
        .andExpect(jsonPath("$.data.startTime").doesNotExist())
        .andExpect(jsonPath("$.data.schedules[0].scheduleId").value(8))
        .andExpect(jsonPath("$.data.schedules[0].title").value("1차 합주"))
        .andExpect(jsonPath("$.data.schedules[0].kind").value("PRACTICE"))
        .andExpect(jsonPath("$.data.schedules[0].date").value("2026-12-05"))
        .andExpect(jsonPath("$.data.schedules[0].startTime").value("14:00:00"))
        .andExpect(jsonPath("$.data.schedules[0].endTime").value("17:00:00"))
        .andExpect(jsonPath("$.data.schedules[0].place").value("합정 연습실"))
        .andExpect(jsonPath("$.data.schedules[0].description").value("개인 이펙터 지참"))
        .andExpect(jsonPath("$.data.schedules[0].visibility").value("TEAM"))
        .andExpect(jsonPath("$.data.schedules[0].bands[0].bandName").value("새벽세시"))
        .andExpect(jsonPath("$.data.schedules[0].author.nickname").value("기타리스트"))
        .andExpect(jsonPath("$.data.schedules[0].isMine").value(true));
  }

  @Test
  @DisplayName("월간: scope=TEAM을 서비스에 넘긴다")
  void monthPassesTeamScope() throws Exception {
    given(scheduleService.month(12L, 7L, YearMonth.of(2026, 12), FeedScope.TEAM))
        .willReturn(new ScheduleMonthResponse(null, null, List.of()));

    getWithToken(CONCERT_URL + "?yearMonth=2026-12&scope=TEAM")
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.schedules").isEmpty());
  }

  @Test
  @DisplayName("월간: yearMonth가 없거나 형식이 틀리거나 scope가 enum 밖이면 500이 아니라 400 COMMON_004다")
  void monthBadParameters() throws Exception {
    getWithToken(CONCERT_URL)
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("COMMON_004"));
    getWithToken(CONCERT_URL + "?yearMonth=2026-13")
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("COMMON_004"));
    getWithToken(CONCERT_URL + "?yearMonth=abcd")
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("COMMON_004"));
    getWithToken(CONCERT_URL + "?yearMonth=2026-12&scope=SOME")
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("COMMON_004"));
    verifyNoInteractions(scheduleService);
  }

  @Test
  @DisplayName("월간: 공연이 없으면 404 CONCERT_001, 참여 팀 멤버가 아니면 403 AUTH_005다")
  void monthErrors() throws Exception {
    given(scheduleService.month(eq(12L), eq(7L), any(), any()))
        .willThrow(new BusinessException(ConcertErrorCode.CONCERT_NOT_FOUND))
        .willThrow(new BusinessException(AuthErrorCode.FORBIDDEN));

    getWithToken(CONCERT_URL + "?yearMonth=2026-12")
        .andExpect(status().isNotFound())
        .andExpect(jsonPath("$.code").value("CONCERT_001"));
    getWithToken(CONCERT_URL + "?yearMonth=2026-12")
        .andExpect(status().isForbidden())
        .andExpect(jsonPath("$.code").value("AUTH_005"));
  }

  // ---- 상세 ----

  @Test
  @DisplayName("상세: 월간 항목과 같은 모양을 내려준다")
  void detailReturnsSchedule() throws Exception {
    given(scheduleService.detail(40L, 7L)).willReturn(item());

    getWithToken(SCHEDULE_URL)
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.scheduleId").value(8))
        .andExpect(jsonPath("$.data.isMine").value(true));
  }

  @Test
  @DisplayName("상세: 일정이 없으면 404 CONCERT_006이다")
  void detailNotFound() throws Exception {
    given(scheduleService.detail(40L, 7L))
        .willThrow(new BusinessException(ConcertErrorCode.SCHEDULE_NOT_FOUND));

    getWithToken(SCHEDULE_URL)
        .andExpect(status().isNotFound())
        .andExpect(jsonPath("$.code").value("CONCERT_006"));
  }

  @ParameterizedTest
  @ValueSource(
      strings = {"/api/v1/schedules/abc", "/api/v1/concerts/abc/schedules?yearMonth=2026-12"})
  @DisplayName("숫자가 아닌 id는 400 COMMON_004다")
  void nonNumericId(String url) throws Exception {
    getWithToken(url)
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("COMMON_004"));
  }

  // ---- 수정·삭제 ----

  @Test
  @DisplayName("수정에 성공하면 200과 빈 data를 돌려주고, 경로의 일정 ID·토큰의 사용자 ID를 넘긴다")
  void updateReturns200() throws Exception {
    putSchedule(VALID_BODY)
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.code").value("COMMON_000"))
        .andExpect(jsonPath("$.data").isMap())
        .andExpect(jsonPath("$.data").isEmpty());

    verify(scheduleService).update(eq(40L), eq(7L), any(ScheduleWriteRequest.class));
  }

  @Test
  @DisplayName("수정: 검증 실패는 400이고 서비스를 부르지 않는다")
  void updateValidation() throws Exception {
    putSchedule("{}")
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("COMMON_004"));
    verifyNoInteractions(scheduleService);
  }

  @Test
  @DisplayName("수정: 일정 없음 404 CONCERT_006, 등록자 아님 403 AUTH_005")
  void updateErrors() throws Exception {
    willThrow(new BusinessException(ConcertErrorCode.SCHEDULE_NOT_FOUND))
        .willThrow(new BusinessException(AuthErrorCode.FORBIDDEN))
        .given(scheduleService)
        .update(eq(40L), eq(7L), any(ScheduleWriteRequest.class));

    putSchedule(VALID_BODY)
        .andExpect(status().isNotFound())
        .andExpect(jsonPath("$.code").value("CONCERT_006"));
    putSchedule(VALID_BODY)
        .andExpect(status().isForbidden())
        .andExpect(jsonPath("$.code").value("AUTH_005"));
  }

  @Test
  @DisplayName("삭제에 성공하면 200과 빈 data를 돌려준다")
  void deleteReturns200() throws Exception {
    mockMvc
        .perform(delete(SCHEDULE_URL).header(HttpHeaders.AUTHORIZATION, bearer()))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data").isMap())
        .andExpect(jsonPath("$.data").isEmpty());

    verify(scheduleService).delete(40L, 7L);
  }

  @Test
  @DisplayName("삭제: 등록자 아님 403 AUTH_005")
  void deleteForbidden() throws Exception {
    willThrow(new BusinessException(AuthErrorCode.FORBIDDEN))
        .given(scheduleService)
        .delete(40L, 7L);

    mockMvc
        .perform(delete(SCHEDULE_URL).header(HttpHeaders.AUTHORIZATION, bearer()))
        .andExpect(status().isForbidden())
        .andExpect(jsonPath("$.code").value("AUTH_005"));
  }
}
