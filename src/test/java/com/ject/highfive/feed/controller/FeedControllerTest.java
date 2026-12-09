package com.ject.highfive.feed.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.willThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.ject.highfive.concert.exception.ConcertErrorCode;
import com.ject.highfive.feed.dto.FeedCreateResponse;
import com.ject.highfive.feed.dto.FeedWriteRequest;
import com.ject.highfive.feed.entity.FeedVisibility;
import com.ject.highfive.feed.service.FeedService;
import com.ject.highfive.global.exception.AuthErrorCode;
import com.ject.highfive.global.exception.BusinessException;
import com.ject.highfive.global.security.jwt.JwtTokenProvider;
import com.ject.highfive.support.WebMvcSecurityConfig;
import com.ject.highfive.upload.config.UploadConfig;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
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

@WebMvcTest(controllers = FeedController.class)
// 피드 fileKey 검증(@UploadedFileKey)이 업로드 설정(UploadProperties)을 주입받는다
@Import({WebMvcSecurityConfig.class, UploadConfig.class})
class FeedControllerTest {

  private static final String CREATE_URL = "/api/v1/concerts/12/feeds";
  private static final String FEED_URL = "/api/v1/feeds/40";

  @Autowired MockMvc mockMvc;
  @Autowired JwtTokenProvider jwtTokenProvider;
  @MockitoBean FeedService feedService;

  private String bearer() {
    return "Bearer " + jwtTokenProvider.createAccessToken(7L);
  }

  private static final String VALID_BODY =
      """
      {
        "isNotice": false,
        "visibility": "TEAM",
        "bandIds": [3, 4],
        "title": "리허설 장소 공지",
        "body": "이번 주 토요일 리허설은 합주실에서 합니다.",
        "imageFileKeys": ["feed/1.jpg"],
        "attachments": [{"fileKey": "feed/setlist.pdf", "fileName": "셋리스트.pdf"}],
        "linkUrls": ["https://a.example"]
      }
      """;

  private ResultActions postFeed(String body) throws Exception {
    return mockMvc.perform(
        post(CREATE_URL)
            .header(HttpHeaders.AUTHORIZATION, bearer())
            .contentType(MediaType.APPLICATION_JSON)
            .content(body));
  }

  private ResultActions putFeed(String body) throws Exception {
    return mockMvc.perform(
        put(FEED_URL)
            .header(HttpHeaders.AUTHORIZATION, bearer())
            .contentType(MediaType.APPLICATION_JSON)
            .content(body));
  }

  @Test
  @DisplayName("작성에 성공하면 201과 feedId를 돌려주고, 경로의 공연 ID·토큰의 사용자 ID·본문을 서비스에 넘긴다")
  void createReturns201() throws Exception {
    given(feedService.create(eq(12L), eq(7L), any(FeedWriteRequest.class)))
        .willReturn(new FeedCreateResponse(40L));

    postFeed(VALID_BODY)
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.status").value(201))
        .andExpect(jsonPath("$.code").value("COMMON_000"))
        .andExpect(jsonPath("$.data.feedId").value(40));

    ArgumentCaptor<FeedWriteRequest> captor = ArgumentCaptor.forClass(FeedWriteRequest.class);
    verify(feedService).create(eq(12L), eq(7L), captor.capture());
    assertThat(captor.getValue().isNotice()).isFalse();
    assertThat(captor.getValue().visibility()).isEqualTo(FeedVisibility.TEAM);
    assertThat(captor.getValue().bandIds()).containsExactly(3L, 4L);
    assertThat(captor.getValue().attachments().get(0).fileName()).isEqualTo("셋리스트.pdf");
  }

  @Test
  @DisplayName("필수 4개(isNotice, visibility, title, body)만 보내도 201이다 (선택 목록은 안 보냄)")
  void createWithRequiredFieldsOnly() throws Exception {
    given(feedService.create(eq(12L), eq(7L), any(FeedWriteRequest.class)))
        .willReturn(new FeedCreateResponse(41L));

    postFeed(
            """
            {"isNotice": true, "visibility": "ALL", "title": "제목", "body": "본문"}
            """)
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.data.feedId").value(41));
  }

  @Test
  @DisplayName("필수값이 모두 빠지면 400 COMMON_004와 네 필드의 오류를 돌려주고 서비스를 부르지 않는다")
  void createMissingRequiredFields() throws Exception {
    postFeed("{}")
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("COMMON_004"))
        .andExpect(
            jsonPath("$.errors[*].field")
                .value(containsInAnyOrder("isNotice", "visibility", "title", "body")));
    verifyNoInteractions(feedService);
  }

  @ParameterizedTest(name = "{0}")
  @CsvSource({"제목 101자, title, 101", "본문 2001자, body, 2001"})
  @DisplayName("제목·본문이 한도를 넘으면 400 COMMON_004와 그 필드 이름")
  void createTooLongText(String name, String field, int length) throws Exception {
    String longText = "가".repeat(length);
    String title = field.equals("title") ? longText : "제목";
    String body = field.equals("body") ? longText : "본문";

    postFeed(
            "{\"isNotice\": false, \"visibility\": \"ALL\", \"title\": \""
                + title
                + "\", \"body\": \""
                + body
                + "\"}")
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("COMMON_004"))
        .andExpect(jsonPath("$.errors[0].field").value(field));
    verifyNoInteractions(feedService);
  }

  @Test
  @DisplayName("사진 11장, 링크 6개는 400 COMMON_004")
  void createTooManyImagesOrLinks() throws Exception {
    String elevenImages = "\"a\",".repeat(10) + "\"a\"";
    String sixLinks = "\"https://a\",".repeat(5) + "\"https://a\"";

    postFeed(
            "{\"isNotice\": false, \"visibility\": \"ALL\", \"title\": \"t\", \"body\": \"b\","
                + " \"imageFileKeys\": ["
                + elevenImages
                + "], \"linkUrls\": ["
                + sixLinks
                + "]}")
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("COMMON_004"))
        .andExpect(
            jsonPath("$.errors[*].field").value(containsInAnyOrder("imageFileKeys", "linkUrls")));
    verifyNoInteractions(feedService);
  }

  @Test
  @DisplayName("첨부 파일 6개는 400 COMMON_004, 필드는 attachments")
  void createTooManyAttachments() throws Exception {
    String sixFiles =
        "{\"fileKey\": \"feed/a.pdf\", \"fileName\": \"a.pdf\"},".repeat(5)
            + "{\"fileKey\": \"feed/a.pdf\", \"fileName\": \"a.pdf\"}";

    postFeed(
            "{\"isNotice\": false, \"visibility\": \"ALL\", \"title\": \"t\", \"body\": \"b\","
                + " \"attachments\": ["
                + sixFiles
                + "]}")
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("COMMON_004"))
        .andExpect(jsonPath("$.errors[0].field").value("attachments"))
        .andExpect(jsonPath("$.errors[0].reason").value("첨부 파일은 5개까지 올릴 수 있습니다."));
    verifyNoInteractions(feedService);
  }

  @ParameterizedTest(name = "bandIds = {0}")
  @ValueSource(strings = {"[]", "null"})
  @DisplayName("TEAM인데 bandIds가 비어 있거나 null이면 서비스 호출 전에 400 COMMON_004와 errors를 돌려준다")
  void teamWithoutBandIdsIsRejectedWithFieldError(String bandIds) throws Exception {
    postFeed(
            "{\"isNotice\": false, \"visibility\": \"TEAM\", \"bandIds\": "
                + bandIds
                + ", \"title\": \"t\", \"body\": \"b\"}")
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("COMMON_004"))
        .andExpect(jsonPath("$.errors[0].field").value("bandIdsRequiredWhenTeam"))
        .andExpect(jsonPath("$.errors[0].reason").value("공개할 밴드를 하나 이상 골라 주세요."));
    verifyNoInteractions(feedService);
  }

  @Test
  @DisplayName("bandIds를 안 보내도 ALL이면 통과한다 (TEAM일 때만 필수)")
  void allWithoutBandIdsPasses() throws Exception {
    given(feedService.create(eq(12L), eq(7L), any(FeedWriteRequest.class)))
        .willReturn(new FeedCreateResponse(42L));

    postFeed("{\"isNotice\": false, \"visibility\": \"ALL\", \"title\": \"t\", \"body\": \"b\"}")
        .andExpect(status().isCreated());
  }

  @Test
  @DisplayName("첨부 파일의 fileName이 비어 있으면 400 COMMON_004, 필드는 attachments[0].fileName")
  void blankAttachmentFileNameRejected() throws Exception {
    postFeed(
            "{\"isNotice\": false, \"visibility\": \"ALL\", \"title\": \"t\", \"body\": \"b\","
                + " \"attachments\": [{\"fileKey\": \"feed/a.pdf\", \"fileName\": \" \"}]}")
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("COMMON_004"))
        .andExpect(jsonPath("$.errors[0].field").value("attachments[0].fileName"));
    verifyNoInteractions(feedService);
  }

  @Test
  @DisplayName("목록에 없는 visibility는 400이다 (500이 아님)")
  void unknownVisibilityIsBadRequest() throws Exception {
    postFeed(
            "{\"isNotice\": false, \"visibility\": \"EVERYONE\","
                + " \"title\": \"t\", \"body\": \"b\"}")
        .andExpect(status().isBadRequest());
    verifyNoInteractions(feedService);
  }

  @Test
  @DisplayName("서비스의 업무 오류(403 AUTH_005, 404 CONCERT_001)는 그 코드와 상태로 내려간다")
  void createBusinessErrorPassesThrough() throws Exception {
    given(feedService.create(eq(12L), eq(7L), any(FeedWriteRequest.class)))
        .willThrow(new BusinessException(AuthErrorCode.FORBIDDEN))
        .willThrow(new BusinessException(ConcertErrorCode.CONCERT_NOT_FOUND));

    postFeed(VALID_BODY)
        .andExpect(status().isForbidden())
        .andExpect(jsonPath("$.code").value("AUTH_005"));
    postFeed(VALID_BODY)
        .andExpect(status().isNotFound())
        .andExpect(jsonPath("$.code").value("CONCERT_001"));
  }

  @Test
  @DisplayName("경로의 공연 ID가 숫자가 아니면 400 COMMON_004")
  void createNonNumericConcertId() throws Exception {
    mockMvc
        .perform(
            post("/api/v1/concerts/abc/feeds")
                .header(HttpHeaders.AUTHORIZATION, bearer())
                .contentType(MediaType.APPLICATION_JSON)
                .content(VALID_BODY))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("COMMON_004"));
    verifyNoInteractions(feedService);
  }

  @Test
  @DisplayName("토큰 없이 작성·수정·삭제하면 401 AUTH_001이고 서비스를 부르지 않는다")
  void withoutTokenIsUnauthorized() throws Exception {
    mockMvc
        .perform(post(CREATE_URL).contentType(MediaType.APPLICATION_JSON).content(VALID_BODY))
        .andExpect(status().isUnauthorized())
        .andExpect(jsonPath("$.code").value("AUTH_001"));
    mockMvc
        .perform(put(FEED_URL).contentType(MediaType.APPLICATION_JSON).content(VALID_BODY))
        .andExpect(status().isUnauthorized());
    mockMvc.perform(delete(FEED_URL)).andExpect(status().isUnauthorized());
    verifyNoInteractions(feedService);
  }

  @Test
  @DisplayName("수정에 성공하면 200과 빈 data를 돌려주고, 경로의 글 ID와 토큰의 사용자 ID를 넘긴다")
  void updateReturns200() throws Exception {
    putFeed(VALID_BODY)
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.status").value(200))
        .andExpect(jsonPath("$.code").value("COMMON_000"))
        .andExpect(jsonPath("$.data").isMap())
        .andExpect(jsonPath("$.data").isEmpty());

    verify(feedService).update(eq(40L), eq(7L), any(FeedWriteRequest.class));
  }

  @Test
  @DisplayName("수정도 작성과 같은 검증을 한다")
  void updateValidatesBody() throws Exception {
    putFeed("{}")
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("COMMON_004"));
    verifyNoInteractions(feedService);
  }

  @Test
  @DisplayName("수정의 404 CONCERT_004는 그대로 내려간다")
  void updateNotFoundPassesThrough() throws Exception {
    willThrow(new BusinessException(ConcertErrorCode.FEED_NOT_FOUND))
        .given(feedService)
        .update(eq(40L), eq(7L), any(FeedWriteRequest.class));

    putFeed(VALID_BODY)
        .andExpect(status().isNotFound())
        .andExpect(jsonPath("$.code").value("CONCERT_004"));
  }

  @Test
  @DisplayName("삭제에 성공하면 200과 빈 data를 돌려준다")
  void deleteReturns200() throws Exception {
    mockMvc
        .perform(delete(FEED_URL).header(HttpHeaders.AUTHORIZATION, bearer()))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data").isMap())
        .andExpect(jsonPath("$.data").isEmpty());

    verify(feedService).delete(40L, 7L);
  }

  @Test
  @DisplayName("삭제의 403 AUTH_005는 그대로 내려가고, 숫자가 아닌 글 ID는 400 COMMON_004")
  void deleteForbiddenAndNonNumeric() throws Exception {
    willThrow(new BusinessException(AuthErrorCode.FORBIDDEN)).given(feedService).delete(40L, 7L);

    mockMvc
        .perform(delete(FEED_URL).header(HttpHeaders.AUTHORIZATION, bearer()))
        .andExpect(status().isForbidden())
        .andExpect(jsonPath("$.code").value("AUTH_005"));
    mockMvc
        .perform(delete("/api/v1/feeds/abc").header(HttpHeaders.AUTHORIZATION, bearer()))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("COMMON_004"));
  }
}
