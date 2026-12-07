package com.ject.highfive.concert.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.ject.highfive.concert.dto.SongSearchResponse;
import com.ject.highfive.concert.exception.ConcertErrorCode;
import com.ject.highfive.concert.service.SongSearchService;
import com.ject.highfive.global.exception.BusinessException;
import com.ject.highfive.global.security.jwt.JwtTokenProvider;
import com.ject.highfive.support.WebMvcSecurityConfig;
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

@WebMvcTest(controllers = SongController.class)
@Import(WebMvcSecurityConfig.class)
class SongControllerTest {

  private static final String URL = "/api/v1/songs";

  @Autowired MockMvc mockMvc;
  @Autowired JwtTokenProvider jwtTokenProvider;
  @MockitoBean SongSearchService songSearchService;

  private ResultActions search(String query) throws Exception {
    return mockMvc.perform(
        get(URL + query)
            .header(HttpHeaders.AUTHORIZATION, "Bearer " + jwtTokenProvider.createAccessToken(7L)));
  }

  @Test
  @DisplayName("검색어로 곡 목록을 200으로 돌려준다")
  void searchReturnsSongs() throws Exception {
    given(songSearchService.search("oasis"))
        .willReturn(
            new SongSearchResponse(
                List.of(
                    new SongSearchResponse.Song(
                        "abc123", "Wonderwall", "Oasis", 258, "https://img/1"))));

    search("?keyword=oasis")
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.code").value("COMMON_000"))
        .andExpect(jsonPath("$.data.songs[0].trackId").value("abc123"))
        .andExpect(jsonPath("$.data.songs[0].songTitle").value("Wonderwall"))
        .andExpect(jsonPath("$.data.songs[0].artist").value("Oasis"))
        .andExpect(jsonPath("$.data.songs[0].durationSeconds").value(258))
        .andExpect(jsonPath("$.data.songs[0].albumImageUrl").value("https://img/1"));
  }

  @Test
  @DisplayName("결과가 없으면 data.songs는 빈 배열이다")
  void emptyResult() throws Exception {
    given(songSearchService.search("zzzz")).willReturn(new SongSearchResponse(List.of()));

    search("?keyword=zzzz")
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.songs").isArray())
        .andExpect(jsonPath("$.data.songs").isEmpty());
  }

  @Test
  @DisplayName("keyword가 없으면 400 COMMON_004이고 서비스를 부르지 않는다")
  void missingKeyword() throws Exception {
    search("").andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("COMMON_004"));
    verifyNoInteractions(songSearchService);
  }

  @Test
  @DisplayName("keyword가 공백뿐이면 400 COMMON_004이고 서비스를 부르지 않는다")
  void blankKeyword() throws Exception {
    mockMvc
        .perform(
            get(URL)
                .param("keyword", "  ")
                .header(
                    HttpHeaders.AUTHORIZATION, "Bearer " + jwtTokenProvider.createAccessToken(7L)))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("COMMON_004"))
        .andExpect(jsonPath("$.errors[0].field").value("keyword"));
    verifyNoInteractions(songSearchService);
  }

  @Test
  @DisplayName("keyword가 51자면 400 COMMON_004, 한글 50자는 받는다")
  void keywordLength() throws Exception {
    search("?keyword=" + "가".repeat(51))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("COMMON_004"));
    verifyNoInteractions(songSearchService);

    given(songSearchService.search("가".repeat(50))).willReturn(new SongSearchResponse(List.of()));
    search("?keyword=" + "가".repeat(50)).andExpect(status().isOk());
    verify(songSearchService).search("가".repeat(50));
  }

  @Test
  @DisplayName("Spotify가 실패하면 503 CONCERT_013이다")
  void unavailable() throws Exception {
    given(songSearchService.search(any()))
        .willThrow(new BusinessException(ConcertErrorCode.MUSIC_SEARCH_UNAVAILABLE));

    search("?keyword=oasis")
        .andExpect(status().isServiceUnavailable())
        .andExpect(jsonPath("$.code").value("CONCERT_013"));
  }

  @Test
  @DisplayName("토큰 없이 부르면 401 AUTH_001이고 서비스를 부르지 않는다")
  void withoutToken() throws Exception {
    mockMvc
        .perform(get(URL + "?keyword=oasis"))
        .andExpect(status().isUnauthorized())
        .andExpect(jsonPath("$.code").value("AUTH_001"));
    verifyNoInteractions(songSearchService);
  }
}
