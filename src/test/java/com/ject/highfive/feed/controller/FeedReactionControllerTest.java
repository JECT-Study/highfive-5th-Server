package com.ject.highfive.feed.controller;

import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.ject.highfive.concert.exception.ConcertErrorCode;
import com.ject.highfive.feed.dto.FeedReactionResponse;
import com.ject.highfive.feed.service.FeedReactionService;
import com.ject.highfive.global.exception.AuthErrorCode;
import com.ject.highfive.global.exception.BusinessException;
import com.ject.highfive.global.security.jwt.JwtTokenProvider;
import com.ject.highfive.support.WebMvcSecurityConfig;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(controllers = FeedReactionController.class)
@Import(WebMvcSecurityConfig.class)
class FeedReactionControllerTest {

  private static final String REACTION_URL = "/api/v1/feeds/40/reaction";

  @Autowired MockMvc mockMvc;
  @Autowired JwtTokenProvider jwtTokenProvider;
  @MockitoBean FeedReactionService reactionService;

  private String bearer() {
    return "Bearer " + jwtTokenProvider.createAccessToken(7L);
  }

  @Test
  @DisplayName("PUT은 200과 reactionCount를 돌려주고, 경로의 글 ID와 토큰의 사용자 ID를 서비스에 넘긴다")
  void putReturnsCount() throws Exception {
    given(reactionService.react(40L, 7L)).willReturn(new FeedReactionResponse(6));

    mockMvc
        .perform(put(REACTION_URL).header(HttpHeaders.AUTHORIZATION, bearer()))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.code").value("COMMON_000"))
        .andExpect(jsonPath("$.data.reactionCount").value(6));
  }

  @Test
  @DisplayName("DELETE도 200과 reactionCount를 돌려준다")
  void deleteReturnsCount() throws Exception {
    given(reactionService.cancel(40L, 7L)).willReturn(new FeedReactionResponse(5));

    mockMvc
        .perform(delete(REACTION_URL).header(HttpHeaders.AUTHORIZATION, bearer()))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.reactionCount").value(5));
  }

  @Test
  @DisplayName("글 없음은 404 CONCERT_004, 권한 없음은 403 AUTH_005로 내려간다")
  void mapsBusinessErrors() throws Exception {
    given(reactionService.react(40L, 7L))
        .willThrow(new BusinessException(ConcertErrorCode.FEED_NOT_FOUND))
        .willThrow(new BusinessException(AuthErrorCode.FORBIDDEN));

    mockMvc
        .perform(put(REACTION_URL).header(HttpHeaders.AUTHORIZATION, bearer()))
        .andExpect(status().isNotFound())
        .andExpect(jsonPath("$.code").value("CONCERT_004"));
    mockMvc
        .perform(put(REACTION_URL).header(HttpHeaders.AUTHORIZATION, bearer()))
        .andExpect(status().isForbidden())
        .andExpect(jsonPath("$.code").value("AUTH_005"));
  }

  @Test
  @DisplayName("토큰이 없으면 401 AUTH_001, 숫자가 아닌 글 ID는 400 COMMON_004이고 서비스를 부르지 않는다")
  void unauthorizedAndBadId() throws Exception {
    mockMvc
        .perform(put(REACTION_URL))
        .andExpect(status().isUnauthorized())
        .andExpect(jsonPath("$.code").value("AUTH_001"));
    mockMvc
        .perform(put("/api/v1/feeds/abc/reaction").header(HttpHeaders.AUTHORIZATION, bearer()))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("COMMON_004"));
    verifyNoInteractions(reactionService);
  }
}
