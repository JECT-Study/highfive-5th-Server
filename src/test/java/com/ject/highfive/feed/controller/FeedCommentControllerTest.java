package com.ject.highfive.feed.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.willThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.ject.highfive.concert.exception.ConcertErrorCode;
import com.ject.highfive.feed.dto.FeedAuthorResponse;
import com.ject.highfive.feed.dto.FeedCommentCreateRequest;
import com.ject.highfive.feed.dto.FeedCommentCreateResponse;
import com.ject.highfive.feed.dto.FeedCommentResponse;
import com.ject.highfive.feed.service.FeedCommentService;
import com.ject.highfive.global.common.response.PageResponse;
import com.ject.highfive.global.exception.AuthErrorCode;
import com.ject.highfive.global.exception.BusinessException;
import com.ject.highfive.global.security.jwt.JwtTokenProvider;
import com.ject.highfive.support.WebMvcSecurityConfig;
import java.time.LocalDateTime;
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

@WebMvcTest(controllers = FeedCommentController.class)
@Import(WebMvcSecurityConfig.class)
class FeedCommentControllerTest {

  private static final String COMMENTS_URL = "/api/v1/feeds/40/comments";
  private static final String COMMENT_URL = "/api/v1/feeds/40/comments/101";

  @Autowired MockMvc mockMvc;
  @Autowired JwtTokenProvider jwtTokenProvider;
  @MockitoBean FeedCommentService commentService;

  private String bearer() {
    return "Bearer " + jwtTokenProvider.createAccessToken(7L);
  }

  private ResultActions postComment(String body) throws Exception {
    return mockMvc.perform(
        post(COMMENTS_URL)
            .header(HttpHeaders.AUTHORIZATION, bearer())
            .contentType(MediaType.APPLICATION_JSON)
            .content(body));
  }

  @Test
  @DisplayName("작성하면 201과 commentId를 돌려주고, 경로의 글 ID·토큰의 사용자 ID·본문을 서비스에 넘긴다")
  void createReturns201() throws Exception {
    given(commentService.create(eq(40L), eq(7L), any(FeedCommentCreateRequest.class)))
        .willReturn(new FeedCommentCreateResponse(101L));

    postComment("{\"body\": \"확인했습니다!\"}")
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.status").value(201))
        .andExpect(jsonPath("$.code").value("COMMON_000"))
        .andExpect(jsonPath("$.data.commentId").value(101));

    ArgumentCaptor<FeedCommentCreateRequest> captor =
        ArgumentCaptor.forClass(FeedCommentCreateRequest.class);
    verify(commentService).create(eq(40L), eq(7L), captor.capture());
    assertThat(captor.getValue().body()).isEqualTo("확인했습니다!");
  }

  @ParameterizedTest(name = "본문 = [{0}]")
  @ValueSource(strings = {"", "   "})
  @DisplayName("본문이 비어 있으면 400 COMMON_004와 body 오류를 돌려주고 서비스를 부르지 않는다")
  void createBlankBody(String body) throws Exception {
    postComment("{\"body\": \"" + body + "\"}")
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("COMMON_004"))
        .andExpect(jsonPath("$.errors[0].field").value("body"));
    verifyNoInteractions(commentService);
  }

  @Test
  @DisplayName("본문이 없거나 1001자면 400 COMMON_004")
  void createMissingOrTooLongBody() throws Exception {
    postComment("{}")
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("COMMON_004"));
    postComment("{\"body\": \"" + "가".repeat(1001) + "\"}")
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.errors[0].field").value("body"));
    verifyNoInteractions(commentService);
  }

  @Test
  @DisplayName("본문이 1000자면 통과한다")
  void createBodyAtLimit() throws Exception {
    given(commentService.create(eq(40L), eq(7L), any(FeedCommentCreateRequest.class)))
        .willReturn(new FeedCommentCreateResponse(102L));

    postComment("{\"body\": \"" + "가".repeat(1000) + "\"}").andExpect(status().isCreated());
  }

  @Test
  @DisplayName("작성: 서비스가 403·404를 던지면 그 코드로 내려간다")
  void createMapsBusinessErrors() throws Exception {
    given(commentService.create(eq(40L), eq(7L), any(FeedCommentCreateRequest.class)))
        .willThrow(new BusinessException(AuthErrorCode.FORBIDDEN))
        .willThrow(new BusinessException(ConcertErrorCode.FEED_NOT_FOUND));

    postComment("{\"body\": \"a\"}")
        .andExpect(status().isForbidden())
        .andExpect(jsonPath("$.code").value("AUTH_005"));
    postComment("{\"body\": \"a\"}")
        .andExpect(status().isNotFound())
        .andExpect(jsonPath("$.code").value("CONCERT_004"));
  }

  @Test
  @DisplayName("목록은 200과 페이지 응답을 돌려주고 author에는 밴드 정보가 없다")
  void listReturnsPage() throws Exception {
    var comment =
        new FeedCommentResponse(
            101L,
            "확인했습니다!",
            new FeedAuthorResponse(9L, "드러머", "https://img/9"),
            false,
            LocalDateTime.of(2026, 11, 11, 11, 0));
    given(commentService.list(eq(40L), eq(7L), eq(1), eq(10)))
        .willReturn(new PageResponse<>(List.of(comment), 1, 10, 1, 1, false));

    mockMvc
        .perform(get(COMMENTS_URL).header(HttpHeaders.AUTHORIZATION, bearer()))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.content[0].commentId").value(101))
        .andExpect(jsonPath("$.data.content[0].body").value("확인했습니다!"))
        .andExpect(jsonPath("$.data.content[0].isMine").value(false))
        .andExpect(jsonPath("$.data.content[0].createdAt").value("2026-11-11T11:00:00"))
        .andExpect(jsonPath("$.data.content[0].author.userId").value(9))
        .andExpect(jsonPath("$.data.content[0].author.nickname").value("드러머"))
        .andExpect(jsonPath("$.data.content[0].author.profileImageUrl").value("https://img/9"))
        .andExpect(jsonPath("$.data.content[0].author.bandId").doesNotExist())
        .andExpect(jsonPath("$.data.content[0].author.bandName").doesNotExist())
        .andExpect(jsonPath("$.data.page").value(1))
        .andExpect(jsonPath("$.data.hasNext").value(false));
  }

  @Test
  @DisplayName("목록: page는 1보다 작으면 1, size는 1보다 작으면 10·100을 넘으면 100으로 맞춘다")
  void listClampsPaging() throws Exception {
    given(commentService.list(any(), any(), anyInt(), anyInt()))
        .willReturn(new PageResponse<>(List.of(), 1, 10, 0, 0, false));

    mockMvc
        .perform(get(COMMENTS_URL + "?page=0&size=0").header(HttpHeaders.AUTHORIZATION, bearer()))
        .andExpect(status().isOk());
    verify(commentService).list(40L, 7L, 1, 10);

    mockMvc
        .perform(get(COMMENTS_URL + "?page=3&size=500").header(HttpHeaders.AUTHORIZATION, bearer()))
        .andExpect(status().isOk());
    verify(commentService).list(40L, 7L, 3, 100);
  }

  @Test
  @DisplayName("목록: 10000을 넘는 page나 숫자가 아닌 page는 400 COMMON_004")
  void listRejectsBadPage() throws Exception {
    mockMvc
        .perform(get(COMMENTS_URL + "?page=10001").header(HttpHeaders.AUTHORIZATION, bearer()))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("COMMON_004"));
    mockMvc
        .perform(get(COMMENTS_URL + "?page=abc").header(HttpHeaders.AUTHORIZATION, bearer()))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("COMMON_004"));
    verifyNoInteractions(commentService);
  }

  @Test
  @DisplayName("삭제하면 200과 빈 data를 돌려주고, 경로의 글·댓글 ID와 토큰의 사용자 ID를 서비스에 넘긴다")
  void deleteReturns200() throws Exception {
    mockMvc
        .perform(delete(COMMENT_URL).header(HttpHeaders.AUTHORIZATION, bearer()))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.code").value("COMMON_000"))
        .andExpect(jsonPath("$.data").isEmpty());

    verify(commentService).delete(40L, 101L, 7L);
  }

  @Test
  @DisplayName("삭제: 댓글 없음 404 CONCERT_005, 남의 댓글 403 AUTH_005")
  void deleteMapsBusinessErrors() throws Exception {
    willThrow(new BusinessException(ConcertErrorCode.COMMENT_NOT_FOUND))
        .willThrow(new BusinessException(AuthErrorCode.FORBIDDEN))
        .given(commentService)
        .delete(40L, 101L, 7L);

    mockMvc
        .perform(delete(COMMENT_URL).header(HttpHeaders.AUTHORIZATION, bearer()))
        .andExpect(status().isNotFound())
        .andExpect(jsonPath("$.code").value("CONCERT_005"));
    mockMvc
        .perform(delete(COMMENT_URL).header(HttpHeaders.AUTHORIZATION, bearer()))
        .andExpect(status().isForbidden())
        .andExpect(jsonPath("$.code").value("AUTH_005"));
  }

  @Test
  @DisplayName("토큰이 없으면 401 AUTH_001이고 서비스를 부르지 않는다")
  void withoutTokenIs401() throws Exception {
    mockMvc
        .perform(get(COMMENTS_URL))
        .andExpect(status().isUnauthorized())
        .andExpect(jsonPath("$.code").value("AUTH_001"));
    verifyNoInteractions(commentService);
  }

  @Test
  @DisplayName("숫자가 아닌 글 ID는 400 COMMON_004")
  void nonNumericIdIs400() throws Exception {
    mockMvc
        .perform(get("/api/v1/feeds/abc/comments").header(HttpHeaders.AUTHORIZATION, bearer()))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("COMMON_004"));
    verifyNoInteractions(commentService);
  }
}
