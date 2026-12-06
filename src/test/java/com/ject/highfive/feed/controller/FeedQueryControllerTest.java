package com.ject.highfive.feed.controller;

import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.ject.highfive.concert.exception.ConcertErrorCode;
import com.ject.highfive.feed.dto.FeedAttachmentResponse;
import com.ject.highfive.feed.dto.FeedAuthorResponse;
import com.ject.highfive.feed.dto.FeedBandResponse;
import com.ject.highfive.feed.dto.FeedDetailResponse;
import com.ject.highfive.feed.dto.FeedImageResponse;
import com.ject.highfive.feed.dto.FeedListItemResponse;
import com.ject.highfive.feed.dto.FeedNoticeItemResponse;
import com.ject.highfive.feed.entity.FeedScope;
import com.ject.highfive.feed.entity.FeedSort;
import com.ject.highfive.feed.entity.FeedVisibility;
import com.ject.highfive.feed.service.FeedQueryService;
import com.ject.highfive.global.common.response.PageResponse;
import com.ject.highfive.global.exception.AuthErrorCode;
import com.ject.highfive.global.exception.BusinessException;
import com.ject.highfive.global.security.jwt.JwtTokenProvider;
import com.ject.highfive.support.WebMvcSecurityConfig;
import java.time.LocalDateTime;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

@WebMvcTest(controllers = FeedQueryController.class)
@Import(WebMvcSecurityConfig.class)
class FeedQueryControllerTest {

  private static final String FEEDS_URL = "/api/v1/concerts/12/feeds";
  private static final String NOTICES_URL = "/api/v1/concerts/12/feeds/notices";
  private static final String DETAIL_URL = "/api/v1/feeds/40";
  private static final FeedAuthorResponse AUTHOR =
      new FeedAuthorResponse(7L, "기타리스트", "https://img/7");
  private static final LocalDateTime AT = LocalDateTime.of(2026, 11, 11, 10, 20);

  @Autowired MockMvc mockMvc;
  @Autowired JwtTokenProvider jwtTokenProvider;
  @MockitoBean FeedQueryService queryService;

  private ResultActions getWithToken(String url) throws Exception {
    return mockMvc.perform(
        get(url)
            .header(HttpHeaders.AUTHORIZATION, "Bearer " + jwtTokenProvider.createAccessToken(7L)));
  }

  private static <T> PageResponse<T> page(List<T> content, int page, int size, boolean hasNext) {
    return new PageResponse<>(content, page, size, content.size(), 1, hasNext);
  }

  // ---- 목록 ----

  @Test
  @DisplayName("목록: 카드 필드와 페이징 필드를 내려주고, 기본 scope=ALL·sort=LATEST·page=1·size=10을 넘긴다")
  void listReturnsCards() throws Exception {
    FeedListItemResponse item =
        new FeedListItemResponse(
            40L,
            false,
            FeedVisibility.ALL,
            "제목",
            "본문 미리보기",
            "https://cdn/a.jpg",
            AUTHOR,
            List.of(new FeedBandResponse(3L, "새벽세시")),
            3,
            5,
            true,
            true,
            AT);
    given(queryService.list(12L, 7L, FeedScope.ALL, FeedSort.LATEST, 1, 10))
        .willReturn(page(List.of(item), 1, 10, false));

    getWithToken(FEEDS_URL)
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.code").value("COMMON_000"))
        .andExpect(jsonPath("$.data.content[0].feedId").value(40))
        .andExpect(jsonPath("$.data.content[0].isNotice").value(false))
        .andExpect(jsonPath("$.data.content[0].visibility").value("ALL"))
        .andExpect(jsonPath("$.data.content[0].bodyPreview").value("본문 미리보기"))
        .andExpect(jsonPath("$.data.content[0].thumbnailUrl").value("https://cdn/a.jpg"))
        .andExpect(jsonPath("$.data.content[0].author.nickname").value("기타리스트"))
        .andExpect(jsonPath("$.data.content[0].bands[0].bandName").value("새벽세시"))
        .andExpect(jsonPath("$.data.content[0].commentCount").value(3))
        .andExpect(jsonPath("$.data.content[0].reactionCount").value(5))
        .andExpect(jsonPath("$.data.content[0].isReacted").value(true))
        .andExpect(jsonPath("$.data.content[0].isMine").value(true))
        .andExpect(jsonPath("$.data.content[0].createdAt").value("2026-11-11T10:20:00"))
        .andExpect(jsonPath("$.data.page").value(1))
        .andExpect(jsonPath("$.data.size").value(10))
        .andExpect(jsonPath("$.data.totalElements").value(1))
        .andExpect(jsonPath("$.data.totalPages").value(1))
        .andExpect(jsonPath("$.data.hasNext").value(false));
  }

  @Test
  @DisplayName("목록: scope·sort를 넘기고, page 0은 1, size가 0이면 10, 101이면 100으로 보정한다")
  void listPassesAndClampsParams() throws Exception {
    given(
            queryService.list(
                eq(12L), eq(7L), eq(FeedScope.TEAM), eq(FeedSort.OLDEST), anyInt(), anyInt()))
        .willReturn(page(List.of(), 1, 100, false));

    getWithToken(FEEDS_URL + "?scope=TEAM&sort=OLDEST&page=0&size=101").andExpect(status().isOk());
    verify(queryService).list(12L, 7L, FeedScope.TEAM, FeedSort.OLDEST, 1, 100);

    getWithToken(FEEDS_URL + "?scope=TEAM&sort=OLDEST&size=0").andExpect(status().isOk());
    verify(queryService).list(12L, 7L, FeedScope.TEAM, FeedSort.OLDEST, 1, 10);
  }

  @Test
  @DisplayName("목록: 잘못된 scope·sort, 숫자가 아닌 공연 id, 10000 넘는 page는 400 COMMON_004")
  void listBadParams() throws Exception {
    getWithToken(FEEDS_URL + "?scope=MINE")
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("COMMON_004"));
    getWithToken(FEEDS_URL + "?sort=RANDOM")
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("COMMON_004"));
    getWithToken("/api/v1/concerts/abc/feeds")
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("COMMON_004"));
    getWithToken(FEEDS_URL + "?page=10001")
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("COMMON_004"));
    verifyNoInteractions(queryService);
  }

  @Test
  @DisplayName("목록: 토큰이 없으면 401 AUTH_001")
  void listRequiresLogin() throws Exception {
    mockMvc
        .perform(get(FEEDS_URL))
        .andExpect(status().isUnauthorized())
        .andExpect(jsonPath("$.code").value("AUTH_001"));
  }

  @Test
  @DisplayName("목록: 서비스의 403·404를 그대로 내려준다")
  void listPassesBusinessErrors() throws Exception {
    given(queryService.list(12L, 7L, FeedScope.ALL, FeedSort.LATEST, 1, 10))
        .willThrow(new BusinessException(AuthErrorCode.FORBIDDEN))
        .willThrow(new BusinessException(ConcertErrorCode.CONCERT_NOT_FOUND));

    getWithToken(FEEDS_URL)
        .andExpect(status().isForbidden())
        .andExpect(jsonPath("$.code").value("AUTH_005"));
    getWithToken(FEEDS_URL)
        .andExpect(status().isNotFound())
        .andExpect(jsonPath("$.code").value("CONCERT_001"));
  }

  // ---- 공지 ----

  @Test
  @DisplayName("공지: 카드 필드는 제목·작성자·밴드·시각뿐이고, 상단 영역 호출(page=1&size=2)을 그대로 넘긴다")
  void noticesTopArea() throws Exception {
    FeedNoticeItemResponse item =
        new FeedNoticeItemResponse(
            40L,
            FeedVisibility.ALL,
            "리허설 순서 확정",
            AUTHOR,
            List.of(new FeedBandResponse(3L, "새벽세시")),
            AT);
    given(queryService.listNotices(12L, 7L, FeedScope.ALL, 1, 2))
        .willReturn(new PageResponse<>(List.of(item), 1, 2, 5, 3, true));

    getWithToken(NOTICES_URL + "?page=1&size=2")
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.content[0].feedId").value(40))
        .andExpect(jsonPath("$.data.content[0].title").value("리허설 순서 확정"))
        .andExpect(jsonPath("$.data.content[0].visibility").value("ALL"))
        .andExpect(jsonPath("$.data.content[0].author.userId").value(7))
        .andExpect(jsonPath("$.data.content[0].bands[0].bandId").value(3))
        .andExpect(jsonPath("$.data.content[0].bodyPreview").doesNotExist())
        .andExpect(jsonPath("$.data.content[0].thumbnailUrl").doesNotExist())
        .andExpect(jsonPath("$.data.content[0].reactionCount").doesNotExist())
        .andExpect(jsonPath("$.data.size").value(2))
        .andExpect(jsonPath("$.data.totalElements").value(5))
        .andExpect(jsonPath("$.data.totalPages").value(3))
        .andExpect(jsonPath("$.data.hasNext").value(true));
  }

  @Test
  @DisplayName("공지: 기본값은 scope=ALL·page=1·size=10 (공지사항 화면), 잘못된 scope는 400")
  void noticesDefaultsAndBadScope() throws Exception {
    given(queryService.listNotices(12L, 7L, FeedScope.ALL, 1, 10))
        .willReturn(page(List.of(), 1, 10, false));

    getWithToken(NOTICES_URL).andExpect(status().isOk());
    verify(queryService).listNotices(12L, 7L, FeedScope.ALL, 1, 10);

    getWithToken(NOTICES_URL + "?scope=MINE").andExpect(status().isBadRequest());
  }

  // ---- 상세 ----

  @Test
  @DisplayName("상세: 4.4 응답 필드를 모두 내려준다. 수정 전이면 updatedAt은 null")
  void detailReturnsAllFields() throws Exception {
    FeedDetailResponse detail =
        new FeedDetailResponse(
            40L,
            true,
            FeedVisibility.ALL,
            "리허설 장소 공지",
            "본문",
            List.of(new FeedImageResponse("feed/abc.jpg", "https://cdn/abc.jpg")),
            List.of(
                new FeedAttachmentResponse(
                    "feed/setlist.pdf", "셋리스트.pdf", "https://cdn/setlist.pdf", null)),
            List.of("https://link/1"),
            AUTHOR,
            List.of(new FeedBandResponse(3L, "새벽세시")),
            5,
            true,
            true,
            AT,
            null);
    given(queryService.detail(40L, 7L)).willReturn(detail);

    getWithToken(DETAIL_URL)
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.feedId").value(40))
        .andExpect(jsonPath("$.data.isNotice").value(true))
        .andExpect(jsonPath("$.data.body").value("본문"))
        .andExpect(jsonPath("$.data.images[0].fileKey").value("feed/abc.jpg"))
        .andExpect(jsonPath("$.data.images[0].url").value("https://cdn/abc.jpg"))
        .andExpect(jsonPath("$.data.attachments[0].fileName").value("셋리스트.pdf"))
        .andExpect(jsonPath("$.data.attachments[0].sizeBytes").doesNotExist())
        .andExpect(jsonPath("$.data.linkUrls[0]").value("https://link/1"))
        .andExpect(jsonPath("$.data.author.userId").value(7))
        .andExpect(jsonPath("$.data.bands[0].bandName").value("새벽세시"))
        .andExpect(jsonPath("$.data.reactionCount").value(5))
        .andExpect(jsonPath("$.data.isReacted").value(true))
        .andExpect(jsonPath("$.data.isMine").value(true))
        .andExpect(jsonPath("$.data.createdAt").value("2026-11-11T10:20:00"))
        .andExpect(jsonPath("$.data.updatedAt").doesNotExist());
  }

  @Test
  @DisplayName("상세: 글 없음 404 CONCERT_004, 공개 대상 아님 403, 숫자가 아닌 id 400, 토큰 없음 401")
  void detailErrors() throws Exception {
    given(queryService.detail(40L, 7L))
        .willThrow(new BusinessException(ConcertErrorCode.FEED_NOT_FOUND))
        .willThrow(new BusinessException(AuthErrorCode.FORBIDDEN));

    getWithToken(DETAIL_URL)
        .andExpect(status().isNotFound())
        .andExpect(jsonPath("$.code").value("CONCERT_004"));
    getWithToken(DETAIL_URL)
        .andExpect(status().isForbidden())
        .andExpect(jsonPath("$.code").value("AUTH_005"));
    getWithToken("/api/v1/feeds/abc")
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("COMMON_004"));
    mockMvc
        .perform(get(DETAIL_URL))
        .andExpect(status().isUnauthorized())
        .andExpect(jsonPath("$.code").value("AUTH_001"));
  }
}
