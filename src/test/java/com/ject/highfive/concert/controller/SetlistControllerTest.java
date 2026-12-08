package com.ject.highfive.concert.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.ject.highfive.concert.dto.LineupResponse;
import com.ject.highfive.concert.dto.SetlistResponse;
import com.ject.highfive.concert.dto.SetlistSongResponse;
import com.ject.highfive.concert.entity.SetlistSongType;
import com.ject.highfive.concert.exception.ConcertErrorCode;
import com.ject.highfive.concert.service.SetlistService;
import com.ject.highfive.global.exception.AuthErrorCode;
import com.ject.highfive.global.exception.BusinessException;
import com.ject.highfive.global.security.jwt.JwtTokenProvider;
import com.ject.highfive.support.WebMvcSecurityConfig;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

@WebMvcTest(controllers = SetlistController.class)
@Import(WebMvcSecurityConfig.class)
class SetlistControllerTest {

  private static final String URL = "/api/v1/concerts/10/teams/3/setlist";

  private static final String VALID_BODY =
      """
      {"songs":[
        {"type":"ORIGINAL","songTitle":"새벽의 노래","durationSeconds":252},
        {"type":"SEARCHED","trackId":"abc123","songTitle":"Wonderwall",
         "artist":"Oasis","durationSeconds":258,"albumImageUrl":"https://img/1"}]}
      """;

  private static final String INVALID_BODY =
      """
      {"songs":[
        {"type":"ORIGINAL","songTitle":"곡","trackId":"x"},
        {"type":"SEARCHED","songTitle":"Wonderwall"}]}
      """;

  @Autowired MockMvc mockMvc;
  @Autowired JwtTokenProvider jwtTokenProvider;
  @MockitoBean SetlistService setlistService;

  private String bearer() {
    return "Bearer " + jwtTokenProvider.createAccessToken(7L);
  }

  private ResultActions save(String body) throws Exception {
    return mockMvc.perform(
        put(URL)
            .header(HttpHeaders.AUTHORIZATION, bearer())
            .contentType(MediaType.APPLICATION_JSON)
            .content(body));
  }

  @Test
  @DisplayName("조회는 200과 곡 목록을 준다")
  void getReturnsSongs() throws Exception {
    given(setlistService.get(10L, 3L, 7L))
        .willReturn(
            new SetlistResponse(
                true,
                true,
                new LineupResponse.BandInfo(3L, "소음공장", null, List.of(), null, 4),
                List.of(
                    new SetlistSongResponse(
                        SetlistSongType.SEARCHED,
                        "abc123",
                        "Wonderwall",
                        "Oasis",
                        258,
                        "https://img/1",
                        "https://open.spotify.com/track/abc123"))));

    mockMvc
        .perform(get(URL).header(HttpHeaders.AUTHORIZATION, bearer()))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.isHost").value(true))
        .andExpect(jsonPath("$.data.canEdit").value(true))
        .andExpect(jsonPath("$.data.band.name").value("소음공장"))
        .andExpect(jsonPath("$.data.songs[0].type").value("SEARCHED"))
        .andExpect(
            jsonPath("$.data.songs[0].externalUrl").value("https://open.spotify.com/track/abc123"));
  }

  @Test
  @DisplayName("저장은 200과 빈 data를 주고 서비스에 요청을 넘긴다")
  void saveReturnsOk() throws Exception {
    save(VALID_BODY).andExpect(status().isOk()).andExpect(jsonPath("$.code").value("COMMON_000"));
    verify(setlistService).replace(Mockito.eq(10L), Mockito.eq(3L), Mockito.eq(7L), any());
  }

  @Test
  @DisplayName("빈 배열 저장은 200이다")
  void saveEmpty() throws Exception {
    save("{\"songs\":[]}").andExpect(status().isOk());
  }

  @Test
  @DisplayName("검증에 실패하면 400 COMMON_004와 곡별 필드 오류를 주고 서비스를 부르지 않는다")
  void saveInvalid() throws Exception {
    String body =
        save(INVALID_BODY)
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.code").value("COMMON_004"))
            .andReturn()
            .getResponse()
            .getContentAsString();
    org.assertj.core.api.Assertions.assertThat(body).contains("songs[0]").contains("songs[1]");
    verifyNoInteractions(setlistService);
  }

  @Test
  @DisplayName("songs가 없으면 400 COMMON_004다")
  void saveWithoutSongs() throws Exception {
    save("{}").andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("COMMON_004"));
    verifyNoInteractions(setlistService);
  }

  @Test
  @DisplayName("목록에 없는 type은 400이다")
  void saveUnknownType() throws Exception {
    save("{\"songs\":[{\"type\":\"COVER\",\"songTitle\":\"곡\"}]}")
        .andExpect(status().isBadRequest());
    verifyNoInteractions(setlistService);
  }

  @Test
  @DisplayName("서비스가 던진 403·404를 그대로 응답한다")
  void propagatesErrors() throws Exception {
    given(setlistService.get(10L, 3L, 7L))
        .willThrow(new BusinessException(ConcertErrorCode.TEAM_NOT_PARTICIPATING));
    Mockito.doThrow(new BusinessException(AuthErrorCode.FORBIDDEN))
        .when(setlistService)
        .replace(Mockito.eq(10L), Mockito.eq(3L), Mockito.eq(7L), any());

    mockMvc
        .perform(get(URL).header(HttpHeaders.AUTHORIZATION, bearer()))
        .andExpect(status().isNotFound())
        .andExpect(jsonPath("$.code").value("CONCERT_007"));
    save("{\"songs\":[]}")
        .andExpect(status().isForbidden())
        .andExpect(jsonPath("$.code").value("AUTH_005"));
  }

  @Test
  @DisplayName("끝난 공연에 저장하면 409 CONCERT_016이다")
  void saveEndedConcert() throws Exception {
    Mockito.doThrow(new BusinessException(ConcertErrorCode.SETLIST_CONCERT_ENDED))
        .when(setlistService)
        .replace(Mockito.eq(10L), Mockito.eq(3L), Mockito.eq(7L), any());

    save("{\"songs\":[]}")
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.code").value("CONCERT_016"));
  }

  @Test
  @DisplayName("토큰 없이 부르면 401 AUTH_001이다")
  void withoutToken() throws Exception {
    mockMvc
        .perform(get(URL))
        .andExpect(status().isUnauthorized())
        .andExpect(jsonPath("$.code").value("AUTH_001"));
    verifyNoInteractions(setlistService);
  }
}
