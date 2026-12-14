package com.ject.highfive.concert.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.hamcrest.Matchers.nullValue;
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

import com.ject.highfive.code.entity.GenreCode;
import com.ject.highfive.concert.dto.ConcertCreateRequest;
import com.ject.highfive.concert.dto.ConcertCreateResponse;
import com.ject.highfive.concert.dto.ConcertDetailResponse;
import com.ject.highfive.concert.dto.ConcertUpdateRequest;
import com.ject.highfive.concert.dto.LineupReorderRequest;
import com.ject.highfive.concert.dto.LineupResponse;
import com.ject.highfive.concert.entity.ConcertStatus;
import com.ject.highfive.concert.entity.Genre;
import com.ject.highfive.concert.exception.ConcertErrorCode;
import com.ject.highfive.concert.service.ConcertQueryService;
import com.ject.highfive.concert.service.ConcertService;
import com.ject.highfive.global.exception.AuthErrorCode;
import com.ject.highfive.global.exception.BusinessException;
import com.ject.highfive.global.security.jwt.JwtTokenProvider;
import com.ject.highfive.recruit.entity.RecruitPostStatus;
import com.ject.highfive.support.WebMvcSecurityConfig;
import com.ject.highfive.upload.config.UploadConfig;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.MethodSource;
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

@WebMvcTest(controllers = ConcertController.class)
// 포스터 주소 검증(@UploadedImageUrl)이 업로드 설정을 쓰므로 함께 올린다
@Import({WebMvcSecurityConfig.class, UploadConfig.class})
class ConcertControllerTest {

  private static final String URL = "/api/v1/concerts";

  @Autowired MockMvc mockMvc;
  @Autowired JwtTokenProvider jwtTokenProvider;
  @MockitoBean ConcertService concertService;
  @MockitoBean ConcertQueryService concertQueryService;

  private String bearer() {
    return "Bearer " + jwtTokenProvider.createAccessToken(7L);
  }

  // 생성·수정 공통 필드의 유효한 값
  private static Map<String, String> commonFields() {
    Map<String, String> fields = new LinkedHashMap<>();
    fields.put("title", "\"겨울 합동공연\"");
    fields.put("genres", "[\"ROCK\", \"INDIE\"]");
    fields.put("genreCustomName", "null");
    fields.put("recruitTeamCount", "3");
    fields.put("performDate", "\"2999-12-20\"");
    fields.put("startTime", "\"19:00:00\"");
    fields.put("endTime", "\"21:00:00\"");
    fields.put("place", "\"홍대 롤링홀\"");
    fields.put("address", "\"서울 마포구 어울마당로 35\"");
    fields.put("region", "\"SEOUL\"");
    fields.put("latitude", "37.5546");
    fields.put("longitude", "126.9238");
    fields.put("rentalFee", "500000");
    fields.put("posterImageUrl", "null");
    return fields;
  }

  private static String toJson(Map<String, String> fields, String field, String rawValue) {
    if (field != null) {
      fields.put(field, rawValue);
    }
    return fields.entrySet().stream()
        .map(e -> "\"" + e.getKey() + "\": " + e.getValue())
        .collect(Collectors.joining(", ", "{", "}"));
  }

  // 유효한 생성 본문에서 한 필드만 바꾼다. rawValue는 JSON 값 그대로 ("\"문자열\"", "3", "null", "[...]")
  private static String bodyWith(String field, String rawValue) {
    Map<String, String> fields = commonFields();
    fields.put("bandId", "3");
    return toJson(fields, field, rawValue);
  }

  // 유효한 수정 본문(bandId 없음)에서 한 필드만 바꾼다
  private static String updateBodyWith(String field, String rawValue) {
    Map<String, String> fields = commonFields();
    fields.put("version", "3");
    return toJson(fields, field, rawValue);
  }

  private ResultActions putConcert(String concertId, String body) throws Exception {
    return mockMvc.perform(
        put(URL + "/" + concertId)
            .header(HttpHeaders.AUTHORIZATION, bearer())
            .contentType(MediaType.APPLICATION_JSON)
            .content(body));
  }

  private ResultActions postConcert(String body) throws Exception {
    return mockMvc.perform(
        post(URL)
            .header(HttpHeaders.AUTHORIZATION, bearer())
            .contentType(MediaType.APPLICATION_JSON)
            .content(body));
  }

  @Test
  @DisplayName("생성에 성공하면 201과 concertId를 돌려주고, 헤더의 사용자 ID를 서비스에 넘긴다")
  void createReturns201() throws Exception {
    given(concertService.create(eq(7L), any())).willReturn(new ConcertCreateResponse(12L));

    postConcert(bodyWith(null, null))
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.status").value(201))
        .andExpect(jsonPath("$.code").value("COMMON_000"))
        .andExpect(jsonPath("$.data.concertId").value(12));
    verify(concertService).create(eq(7L), any());
  }

  // 장르와 직접 입력 값을 함께 바꾼 본문
  private static String createBodyWithGenres(String genres, String customName) {
    Map<String, String> fields = commonFields();
    fields.put("bandId", "3");
    fields.put("genres", genres);
    fields.put("genreCustomName", customName);
    return toJson(fields, null, null);
  }

  private static String updateBodyWithGenres(String genres, String customName) {
    Map<String, String> fields = commonFields();
    fields.put("version", "3");
    fields.put("genres", genres);
    fields.put("genreCustomName", customName);
    return toJson(fields, null, null);
  }

  static Stream<Arguments> invalidEtcCustomNames() {
    return Stream.of(
        Arguments.of("null"),
        Arguments.of("\"   \""),
        Arguments.of("\"" + "가".repeat(11) + "\""),
        Arguments.of("\"시티!팝\""));
  }

  @ParameterizedTest(name = "genres=ETC, genreCustomName={0}")
  @MethodSource("invalidEtcCustomNames")
  @DisplayName("ETC를 골랐는데 직접 입력 값이 없거나 형식이 틀리면 COMMON_004와 genreCustomName 오류 (생성)")
  void etcWithInvalidCustomNameRejected(String customName) throws Exception {
    postConcert(createBodyWithGenres("[\"ROCK\", \"ETC\"]", customName))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("COMMON_004"))
        .andExpect(jsonPath("$.errors[0].field").value("genreCustomName"));
    verifyNoInteractions(concertService);
  }

  @ParameterizedTest(name = "genres=ETC, genreCustomName={0}")
  @MethodSource("invalidEtcCustomNames")
  @DisplayName("ETC를 골랐는데 직접 입력 값이 없거나 형식이 틀리면 COMMON_004와 genreCustomName 오류 (수정)")
  void etcWithInvalidCustomNameRejectedOnUpdate(String customName) throws Exception {
    putConcert("12", updateBodyWithGenres("[\"ROCK\", \"ETC\"]", customName))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("COMMON_004"))
        .andExpect(jsonPath("$.errors[0].field").value("genreCustomName"));
    verifyNoInteractions(concertService);
  }

  @Test
  @DisplayName("ETC와 직접 입력 값을 보내면 생성 요청에 담겨 서비스로 넘어간다")
  void createPassesGenreCustomName() throws Exception {
    given(concertService.create(eq(7L), any())).willReturn(new ConcertCreateResponse(12L));

    postConcert(createBodyWithGenres("[\"ROCK\", \"ETC\"]", "\" 시티팝 \""))
        .andExpect(status().isCreated());

    ArgumentCaptor<ConcertCreateRequest> captor =
        ArgumentCaptor.forClass(ConcertCreateRequest.class);
    verify(concertService).create(eq(7L), captor.capture());
    assertThat(captor.getValue().genreCustomName()).isEqualTo(" 시티팝 ");
    assertThat(captor.getValue().trimmedGenreCustomName()).isEqualTo("시티팝");
  }

  @Test
  @DisplayName("ETC와 직접 입력 값을 보내면 수정 요청에 담겨 서비스로 넘어간다")
  void updatePassesGenreCustomName() throws Exception {
    putConcert("12", updateBodyWithGenres("[\"ROCK\", \"ETC\"]", "\"시티팝\""))
        .andExpect(status().isOk());

    ArgumentCaptor<ConcertUpdateRequest> captor =
        ArgumentCaptor.forClass(ConcertUpdateRequest.class);
    verify(concertService).update(eq(12L), eq(7L), captor.capture());
    assertThat(captor.getValue().genreCustomName()).isEqualTo("시티팝");
  }

  @Test
  @DisplayName("필수값이 모두 빠지면 COMMON_004와 네 필드의 오류를 돌려준다")
  void missingRequiredFieldsReturnFieldErrors() throws Exception {
    postConcert("{}")
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.status").value(400))
        .andExpect(jsonPath("$.code").value("COMMON_004"))
        .andExpect(
            jsonPath("$.errors[*].field")
                .value(containsInAnyOrder("bandId", "title", "genres", "recruitTeamCount")));
    verifyNoInteractions(concertService);
  }

  // 생성·수정이 같은 검증을 쓰는지 함께 확인한다. 한도를 바꾸면 두 DTO를 같이 바꿔야 둘 다 통과한다
  static Stream<Arguments> invalidFields() {
    return Stream.of(
        Arguments.of("title", "\"   \""),
        Arguments.of("title", "\"" + "가".repeat(31) + "\""),
        Arguments.of("genres", "[]"),
        // 기본 본문의 genres에는 ETC가 없으므로 값이 있으면 오류
        Arguments.of("genreCustomName", "\"시티팝\""),
        Arguments.of("recruitTeamCount", "0"),
        Arguments.of("rentalFee", "-1"),
        Arguments.of("place", "\"" + "가".repeat(101) + "\""),
        Arguments.of("address", "\"" + "가".repeat(201) + "\""),
        Arguments.of("region", "\"" + "A".repeat(51) + "\""),
        Arguments.of("latitude", "90.0000001"),
        Arguments.of("latitude", "-91"),
        Arguments.of("longitude", "180.5"),
        Arguments.of("longitude", "-181"),
        Arguments.of("posterImageUrl", "\"" + "a".repeat(501) + "\""),
        Arguments.of("posterImageUrl", "\"ftp://cdn.example.com/poster.png\""));
  }

  @ParameterizedTest(name = "{0} = {1}")
  @MethodSource("invalidFields")
  @DisplayName("한도를 넘거나 형식이 틀린 필드는 COMMON_004와 그 필드 이름을 돌려준다")
  void invalidFieldRejected(String field, String rawValue) throws Exception {
    postConcert(bodyWith(field, rawValue))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("COMMON_004"))
        .andExpect(jsonPath("$.errors[0].field").value(field));
    verifyNoInteractions(concertService);
  }

  @Test
  @DisplayName("한도에 딱 맞는 값(제목 30자, 모집 팀 1, 대관비 0)은 통과한다")
  void boundaryValuesAccepted() throws Exception {
    given(concertService.create(eq(7L), any())).willReturn(new ConcertCreateResponse(12L));
    String body =
        bodyWith("title", "\"" + "가".repeat(30) + "\"")
            .replace("\"recruitTeamCount\": 3", "\"recruitTeamCount\": 1")
            .replace("\"rentalFee\": 500000", "\"rentalFee\": 0");

    postConcert(body).andExpect(status().isCreated());
  }

  @Test
  @DisplayName("목록에 없는 장르 코드는 500이 아니라 400 COMMON_001")
  void unknownGenreIsBadRequest() throws Exception {
    postConcert(bodyWith("genres", "[\"UNKNOWN\"]"))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("COMMON_001"));
    verifyNoInteractions(concertService);
  }

  @Test
  @DisplayName("장르에 null 원소가 있으면 COMMON_004")
  void nullGenreElementRejected() throws Exception {
    postConcert(bodyWith("genres", "[\"ROCK\", null]"))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("COMMON_004"))
        .andExpect(jsonPath("$.errors[0].field").value("genres[1]"));
    verifyNoInteractions(concertService);
  }

  @Test
  @DisplayName("서비스의 업무 오류는 그 코드와 상태로 내려간다")
  void businessErrorPassesThrough() throws Exception {
    given(concertService.create(eq(7L), any()))
        .willThrow(new BusinessException(ConcertErrorCode.PERFORM_TIME_INCOMPLETE));

    postConcert(bodyWith(null, null))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.status").value(400))
        .andExpect(jsonPath("$.code").value("CONCERT_010"));
  }

  @Test
  @DisplayName("수정에 성공하면 200과 빈 data를 돌려주고, 경로의 공연 ID와 헤더의 사용자 ID를 넘긴다")
  void updateReturns200() throws Exception {
    putConcert("12", updateBodyWith(null, null))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.status").value(200))
        .andExpect(jsonPath("$.code").value("COMMON_000"))
        .andExpect(jsonPath("$.data").isMap())
        .andExpect(jsonPath("$.data").isEmpty());

    ArgumentCaptor<ConcertUpdateRequest> captor =
        ArgumentCaptor.forClass(ConcertUpdateRequest.class);
    verify(concertService).update(eq(12L), eq(7L), captor.capture());
    assertThat(captor.getValue().title()).isEqualTo("겨울 합동공연");
    assertThat(captor.getValue().version()).isEqualTo(3L);
    assertThat(captor.getValue().latitude()).isEqualByComparingTo("37.5546");
    assertThat(captor.getValue().longitude()).isEqualByComparingTo("126.9238");
  }

  @ParameterizedTest(name = "latitude={0}, longitude={1}")
  @CsvSource(value = {"null,126.9238", "37.5546,null"})
  @DisplayName("위도와 경도 중 하나만 보내면 COMMON_004 (생성·수정)")
  void onlyOneCoordinateRejected(String latitude, String longitude) throws Exception {
    Map<String, String> create = commonFields();
    create.put("bandId", "3");
    create.put("latitude", latitude);
    create.put("longitude", longitude);
    postConcert(toJson(create, null, null))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("COMMON_004"))
        .andExpect(jsonPath("$.errors[0].field").value("latitude"));

    Map<String, String> update = commonFields();
    update.put("version", "3");
    update.put("latitude", latitude);
    update.put("longitude", longitude);
    putConcert("12", toJson(update, null, null))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("COMMON_004"))
        .andExpect(jsonPath("$.errors[0].field").value("latitude"));
    verifyNoInteractions(concertService);
  }

  @Test
  @DisplayName("장소가 미정(null)인데 위도·경도를 보내면 COMMON_004와 latitude 오류 (생성·수정)")
  void coordinatesWithoutPlaceRejected() throws Exception {
    Map<String, String> create = commonFields();
    create.put("bandId", "3");
    create.put("place", "null");
    postConcert(toJson(create, null, null))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("COMMON_004"))
        .andExpect(jsonPath("$.errors[0].field").value("latitude"));

    Map<String, String> update = commonFields();
    update.put("version", "3");
    update.put("place", "null");
    putConcert("12", toJson(update, null, null))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("COMMON_004"))
        .andExpect(jsonPath("$.errors[0].field").value("latitude"));
    verifyNoInteractions(concertService);
  }

  @Test
  @DisplayName("카카오처럼 소수 12자리가 넘는 좌표도 받는다")
  void longKakaoCoordinatesAccepted() throws Exception {
    given(concertService.create(eq(7L), any())).willReturn(new ConcertCreateResponse(12L));
    Map<String, String> fields = commonFields();
    fields.put("bandId", "3");
    fields.put("latitude", "37.55467883886745");
    fields.put("longitude", "126.92378339422");

    postConcert(toJson(fields, null, null)).andExpect(status().isCreated());
  }

  @Test
  @DisplayName("위도·경도를 둘 다 null로 보내면(장소 미정) 통과한다")
  void bothCoordinatesNullAccepted() throws Exception {
    given(concertService.create(eq(7L), any())).willReturn(new ConcertCreateResponse(12L));

    Map<String, String> fields = commonFields();
    fields.put("bandId", "3");
    fields.put("latitude", "null");
    fields.put("longitude", "null");

    postConcert(toJson(fields, null, null)).andExpect(status().isCreated());
  }

  @Test
  @DisplayName("수정 필수값이 모두 빠지면 COMMON_004와 네 필드의 오류를 돌려준다 (bandId는 받지 않음)")
  void updateMissingRequiredFieldsReturnFieldErrors() throws Exception {
    putConcert("12", "{}")
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("COMMON_004"))
        .andExpect(
            jsonPath("$.errors[*].field")
                .value(containsInAnyOrder("title", "genres", "recruitTeamCount", "version")));
    verifyNoInteractions(concertService);
  }

  @Test
  @DisplayName("수정 요청에 version이 없으면 COMMON_004")
  void updateWithoutVersionRejected() throws Exception {
    putConcert("12", updateBodyWith("version", "null"))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("COMMON_004"))
        .andExpect(jsonPath("$.errors[0].field").value("version"));
    verifyNoInteractions(concertService);
  }

  @ParameterizedTest(name = "{0} = {1}")
  @MethodSource("invalidFields")
  @DisplayName("수정도 생성과 같은 한도로 COMMON_004와 그 필드 이름을 돌려준다")
  void invalidFieldRejectedOnUpdate(String field, String rawValue) throws Exception {
    putConcert("12", updateBodyWith(field, rawValue))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("COMMON_004"))
        .andExpect(jsonPath("$.errors[0].field").value(field));
    verifyNoInteractions(concertService);
  }

  @Test
  @DisplayName("수정도 한도에 딱 맞는 값(제목 30자, 모집 팀 1, 대관비 0)은 통과한다")
  void updateBoundaryValuesAccepted() throws Exception {
    String body =
        updateBodyWith("title", "\"" + "가".repeat(30) + "\"")
            .replace("\"recruitTeamCount\": 3", "\"recruitTeamCount\": 1")
            .replace("\"rentalFee\": 500000", "\"rentalFee\": 0");

    putConcert("12", body).andExpect(status().isOk());
  }

  @Test
  @DisplayName("수정 장르에 null 원소가 있으면 500이 아니라 COMMON_004")
  void updateNullGenreElementRejected() throws Exception {
    putConcert("12", updateBodyWith("genres", "[\"ROCK\", null]"))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("COMMON_004"))
        .andExpect(jsonPath("$.errors[0].field").value("genres[1]"));
    verifyNoInteractions(concertService);
  }

  @Test
  @DisplayName("경로의 공연 ID가 숫자가 아니면 500이 아니라 400 COMMON_004")
  void nonNumericConcertIdIsBadRequest() throws Exception {
    putConcert("abc", updateBodyWith(null, null))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("COMMON_004"));
    verifyNoInteractions(concertService);
  }

  @Test
  @DisplayName("수정 서비스의 업무 오류는 그 코드와 상태로 내려간다")
  void updateBusinessErrorPassesThrough() throws Exception {
    willThrow(new BusinessException(ConcertErrorCode.RECRUIT_TEAM_COUNT_BELOW_JOINED))
        .given(concertService)
        .update(eq(12L), eq(7L), any());

    putConcert("12", updateBodyWith(null, null))
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.status").value(409))
        .andExpect(jsonPath("$.code").value("CONCERT_003"));
  }

  @Test
  @DisplayName("토큰 없이 부르면 401 AUTH_001이고 서비스를 부르지 않는다")
  void withoutTokenIsUnauthorized() throws Exception {
    mockMvc
        .perform(post(URL).contentType(MediaType.APPLICATION_JSON).content(bodyWith(null, null)))
        .andExpect(status().isUnauthorized())
        .andExpect(jsonPath("$.code").value("AUTH_001"));
    verifyNoInteractions(concertService);
  }

  private ResultActions getConcert(String concertId) throws Exception {
    return mockMvc.perform(get(URL + "/" + concertId).header(HttpHeaders.AUTHORIZATION, bearer()));
  }

  private ConcertDetailResponse detailResponse() {
    return new ConcertDetailResponse(
        12L,
        "겨울 합동공연",
        List.of(Genre.ROCK, Genre.INDIE, Genre.ETC),
        "시티팝",
        3,
        LocalDate.of(2999, 12, 20),
        null,
        null,
        "홍대 롤링홀",
        "서울 마포구 어울마당로 35",
        "SEOUL",
        new BigDecimal("37.5546000"),
        new BigDecimal("126.9238000"),
        500000,
        null,
        ConcertStatus.PREPARING,
        3L,
        List.of(3L),
        new ConcertDetailResponse.MyPermissions(false, false),
        new ConcertDetailResponse.Recruitment(
            5L, RecruitPostStatus.RECRUITING, LocalDate.of(2999, 12, 1), 1, 3, 0),
        3L,
        LocalDateTime.of(2026, 11, 11, 14, 2));
  }

  @Test
  @DisplayName("조회에 성공하면 200과 공연·내 권한·모집 현황을 돌려주고, 미정 값은 null로 내려간다")
  void getReturns200() throws Exception {
    given(concertQueryService.getDetail(12L, 7L)).willReturn(detailResponse());

    getConcert("12")
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.code").value("COMMON_000"))
        .andExpect(jsonPath("$.data.concertId").value(12))
        .andExpect(jsonPath("$.data.genres[0]").value("ROCK"))
        .andExpect(jsonPath("$.data.genreCustomName").value("시티팝"))
        .andExpect(jsonPath("$.data.startTime").value(nullValue()))
        .andExpect(jsonPath("$.data.latitude").value(37.5546))
        .andExpect(jsonPath("$.data.longitude").value(126.9238))
        .andExpect(jsonPath("$.data.status").value("PREPARING"))
        .andExpect(jsonPath("$.data.myBandIds[0]").value(3))
        .andExpect(jsonPath("$.data.myPermissions.isHostLeader").value(false))
        .andExpect(jsonPath("$.data.recruitment.status").value("RECRUITING"))
        .andExpect(jsonPath("$.data.recruitment.newInquiryCount").value(0))
        .andExpect(jsonPath("$.data.version").value(3))
        .andExpect(jsonPath("$.data.updatedAt").value("2026-11-11T14:02:00"));
  }

  // 404·403 등 업무 오류가 그대로 내려가는지는 한 번만 본다 (226의 updateBusinessErrorPassesThrough와 같은 기준)
  @Test
  @DisplayName("조회 서비스의 업무 오류는 그 코드와 상태로 내려간다")
  void getBusinessErrorPassesThrough() throws Exception {
    given(concertQueryService.getDetail(12L, 7L))
        .willThrow(new BusinessException(AuthErrorCode.FORBIDDEN));

    getConcert("12")
        .andExpect(status().isForbidden())
        .andExpect(jsonPath("$.status").value(403))
        .andExpect(jsonPath("$.code").value("AUTH_005"));
  }

  @Test
  @DisplayName("경로의 공연 ID가 숫자가 아니면 500이 아니라 400 COMMON_004")
  void getNonNumericConcertIdIsBadRequest() throws Exception {
    getConcert("abc")
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("COMMON_004"));
    verifyNoInteractions(concertQueryService);
  }

  @Test
  @DisplayName("토큰 없이 조회하면 401 AUTH_001이고 서비스를 부르지 않는다")
  void getWithoutTokenIsUnauthorized() throws Exception {
    mockMvc
        .perform(get(URL + "/12"))
        .andExpect(status().isUnauthorized())
        .andExpect(jsonPath("$.code").value("AUTH_001"));
    verifyNoInteractions(concertQueryService);
  }

  private ResultActions getLineup(String concertId) throws Exception {
    return mockMvc.perform(
        get(URL + "/" + concertId + "/lineup").header(HttpHeaders.AUTHORIZATION, bearer()));
  }

  private LineupResponse lineupResponse() {
    return new LineupResponse(
        List.of(
            new LineupResponse.TeamEntry(
                21L,
                1,
                true,
                new LineupResponse.BandInfo(
                    3L,
                    "새벽세시",
                    "https://img/3.png",
                    List.of(GenreCode.ROCK, GenreCode.INDIE, GenreCode.ETC),
                    "시티팝",
                    4),
                List.of("Creep", "한숨", "나는 나비"),
                5),
            new LineupResponse.TeamEntry(
                22L,
                null,
                false,
                new LineupResponse.BandInfo(4L, "토요일밤", null, List.of(), null, 3),
                List.of(),
                0)),
        1);
  }

  @Test
  @DisplayName("라인업 조회에 성공하면 200과 팀·밴드·셋리스트 미리보기·빈 자리 수를 돌려준다. band.genreCustomName도 내려간다")
  void getLineupReturns200() throws Exception {
    given(concertQueryService.getLineup(12L, 7L)).willReturn(lineupResponse());

    getLineup("12")
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.code").value("COMMON_000"))
        .andExpect(jsonPath("$.data.teams[0].concertTeamId").value(21))
        .andExpect(jsonPath("$.data.teams[0].lineupOrder").value(1))
        .andExpect(jsonPath("$.data.teams[0].isHost").value(true))
        .andExpect(jsonPath("$.data.teams[0].band.genres[1]").value("INDIE"))
        .andExpect(jsonPath("$.data.teams[0].band.memberCount").value(4))
        .andExpect(jsonPath("$.data.teams[0].band.genreCustomName").value("시티팝"))
        .andExpect(jsonPath("$.data.teams[1].band.genreCustomName").value(nullValue()))
        .andExpect(jsonPath("$.data.teams[0].setlistPreview[2]").value("나는 나비"))
        .andExpect(jsonPath("$.data.teams[0].setlistTotalCount").value(5))
        .andExpect(jsonPath("$.data.teams[1].lineupOrder").value(nullValue()))
        .andExpect(jsonPath("$.data.teams[1].isHost").value(false))
        .andExpect(jsonPath("$.data.teams[1].band.profileImageUrl").value(nullValue()))
        .andExpect(jsonPath("$.data.teams[1].setlistPreview").isEmpty())
        .andExpect(jsonPath("$.data.emptySlotCount").value(1));
  }

  @Test
  @DisplayName("라인업 서비스의 업무 오류는 그 코드와 상태로 내려간다")
  void getLineupBusinessErrorPassesThrough() throws Exception {
    given(concertQueryService.getLineup(12L, 7L))
        .willThrow(new BusinessException(AuthErrorCode.FORBIDDEN));

    getLineup("12")
        .andExpect(status().isForbidden())
        .andExpect(jsonPath("$.code").value("AUTH_005"));
  }

  @Test
  @DisplayName("라인업 경로의 공연 ID가 숫자가 아니면 400 COMMON_004")
  void getLineupNonNumericConcertIdIsBadRequest() throws Exception {
    getLineup("abc")
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("COMMON_004"));
    verifyNoInteractions(concertQueryService);
  }

  @Test
  @DisplayName("토큰 없이 라인업을 조회하면 401 AUTH_001이다")
  void getLineupWithoutTokenIsUnauthorized() throws Exception {
    mockMvc
        .perform(get(URL + "/12/lineup"))
        .andExpect(status().isUnauthorized())
        .andExpect(jsonPath("$.code").value("AUTH_001"));
    verifyNoInteractions(concertQueryService);
  }

  // ----- 라인업 순서 변경 (JECT-233) -----

  private ResultActions putLineup(String concertId, String body) throws Exception {
    return mockMvc.perform(
        put(URL + "/" + concertId + "/lineup")
            .header(HttpHeaders.AUTHORIZATION, bearer())
            .contentType(MediaType.APPLICATION_JSON)
            .content(body));
  }

  @Test
  @DisplayName("순서 변경에 성공하면 200과 빈 data를 돌려주고, 공연 ID·사용자 ID·밴드 순서를 넘긴다")
  void reorderLineupReturns200() throws Exception {
    putLineup("12", "{\"bandIds\": [7, 3, 12]}")
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.status").value(200))
        .andExpect(jsonPath("$.code").value("COMMON_000"))
        .andExpect(jsonPath("$.data").isMap())
        .andExpect(jsonPath("$.data").isEmpty());

    ArgumentCaptor<LineupReorderRequest> captor =
        ArgumentCaptor.forClass(LineupReorderRequest.class);
    verify(concertService).reorderLineup(eq(12L), eq(7L), captor.capture());
    assertThat(captor.getValue().bandIds()).containsExactly(7L, 3L, 12L);
  }

  @ParameterizedTest
  @ValueSource(
      strings = {"{}", "{\"bandIds\": null}", "{\"bandIds\": []}", "{\"bandIds\": [3, null]}"})
  @DisplayName("bandIds가 없거나 비었거나 null 원소가 있으면 COMMON_004이고 서비스를 부르지 않는다")
  void reorderLineupInvalidBodyRejected(String body) throws Exception {
    putLineup("12", body)
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("COMMON_004"));
    verifyNoInteractions(concertService);
  }

  @Test
  @DisplayName("순서 변경 서비스의 업무 오류는 그 코드와 상태로 내려간다")
  void reorderLineupBusinessErrorPassesThrough() throws Exception {
    willThrow(new BusinessException(ConcertErrorCode.LINEUP_CHANGED))
        .given(concertService)
        .reorderLineup(eq(12L), eq(7L), any());

    putLineup("12", "{\"bandIds\": [3]}")
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.status").value(409))
        .andExpect(jsonPath("$.code").value("CONCERT_014"));
  }

  @Test
  @DisplayName("참여 팀 멤버가 아니면 403 AUTH_005다")
  void reorderLineupForbiddenPassesThrough() throws Exception {
    willThrow(new BusinessException(AuthErrorCode.FORBIDDEN))
        .given(concertService)
        .reorderLineup(eq(12L), eq(7L), any());

    putLineup("12", "{\"bandIds\": [3]}")
        .andExpect(status().isForbidden())
        .andExpect(jsonPath("$.code").value("AUTH_005"));
  }

  @Test
  @DisplayName("순서 변경 경로의 공연 ID가 숫자가 아니면 400 COMMON_004")
  void reorderLineupNonNumericConcertIdIsBadRequest() throws Exception {
    putLineup("abc", "{\"bandIds\": [3]}")
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("COMMON_004"));
    verifyNoInteractions(concertService);
  }

  @Test
  @DisplayName("토큰 없이 순서를 바꾸면 401 AUTH_001이다")
  void reorderLineupWithoutTokenIsUnauthorized() throws Exception {
    mockMvc
        .perform(
            put(URL + "/12/lineup")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"bandIds\": [3]}"))
        .andExpect(status().isUnauthorized())
        .andExpect(jsonPath("$.code").value("AUTH_001"));
    verifyNoInteractions(concertService);
  }

  private ResultActions deleteTeam(String concertId, String bandId) throws Exception {
    return mockMvc.perform(
        delete(URL + "/" + concertId + "/teams/" + bandId)
            .header(HttpHeaders.AUTHORIZATION, bearer()));
  }

  @Test
  @DisplayName("참여 밴드 빼기는 200과 빈 data를 주고 서비스를 부른다")
  void removeTeamReturns200() throws Exception {
    deleteTeam("12", "5")
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.code").value("COMMON_000"));

    verify(concertService).removeTeam(12L, 5L, 7L);
  }

  @Test
  @DisplayName("주최 팀을 빼려 하면 409 CONCERT_008이다")
  void removeTeamHostTeamConflict() throws Exception {
    willThrow(new BusinessException(ConcertErrorCode.HOST_TEAM_NOT_REMOVABLE))
        .given(concertService)
        .removeTeam(12L, 3L, 7L);

    deleteTeam("12", "3")
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.code").value("CONCERT_008"));
  }

  @Test
  @DisplayName("주최 대표자가 아니면 403 AUTH_005이다")
  void removeTeamForbidden() throws Exception {
    willThrow(new BusinessException(AuthErrorCode.FORBIDDEN))
        .given(concertService)
        .removeTeam(12L, 5L, 7L);

    deleteTeam("12", "5")
        .andExpect(status().isForbidden())
        .andExpect(jsonPath("$.code").value("AUTH_005"));
  }

  @Test
  @DisplayName("숫자가 아닌 ID는 400 COMMON_004이고 서비스를 부르지 않는다")
  void removeTeamRejectsNonNumericId() throws Exception {
    deleteTeam("abc", "5")
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("COMMON_004"));
    deleteTeam("12", "abc")
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("COMMON_004"));

    verifyNoInteractions(concertService);
  }

  private ResultActions deleteConcert(String concertId) throws Exception {
    return mockMvc.perform(
        delete(URL + "/" + concertId).header(HttpHeaders.AUTHORIZATION, bearer()));
  }

  @Test
  @DisplayName("공연 삭제는 200과 빈 data를 주고 서비스를 부른다")
  void deleteReturns200() throws Exception {
    deleteConcert("12")
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.code").value("COMMON_000"));

    verify(concertService).delete(12L, 7L);
  }

  @Test
  @DisplayName("티켓 판매가 시작된 공연은 409 CONCERT_009이다")
  void deleteSellingConflict() throws Exception {
    willThrow(new BusinessException(ConcertErrorCode.SELLING_CONCERT_NOT_DELETABLE))
        .given(concertService)
        .delete(12L, 7L);

    deleteConcert("12")
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.code").value("CONCERT_009"));
  }

  @Test
  @DisplayName("공연 삭제에서 숫자가 아닌 ID는 400 COMMON_004이고 서비스를 부르지 않는다")
  void deleteRejectsNonNumericId() throws Exception {
    deleteConcert("abc")
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("COMMON_004"));

    verifyNoInteractions(concertService);
  }
}
