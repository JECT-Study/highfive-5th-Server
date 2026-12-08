package com.ject.highfive.concert.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verify;

import com.ject.highfive.concert.dto.SongSearchResponse;
import com.ject.highfive.concert.exception.ConcertErrorCode;
import com.ject.highfive.concert.music.SpotifyClient;
import com.ject.highfive.concert.music.SpotifyTrack;
import com.ject.highfive.global.exception.BusinessException;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class SongSearchServiceTest {

  @Mock SpotifyClient spotifyClient;
  @InjectMocks SongSearchService songSearchService;

  @Test
  @DisplayName("Spotify 결과를 순서 그대로 응답 모양으로 바꾼다")
  void convertsTracksInOrder() {
    given(spotifyClient.searchTracks("oasis"))
        .willReturn(
            List.of(
                new SpotifyTrack("t1", "Wonderwall", "Oasis", 258, "https://img/1"),
                new SpotifyTrack("t2", "Supersonic", "Oasis", 284, "https://img/2")));

    SongSearchResponse response = songSearchService.search("oasis");

    assertThat(response.songs()).hasSize(2);
    assertThat(response.songs().get(0).trackId()).isEqualTo("t1");
    assertThat(response.songs().get(0).songTitle()).isEqualTo("Wonderwall");
    assertThat(response.songs().get(0).artist()).isEqualTo("Oasis");
    assertThat(response.songs().get(0).durationSeconds()).isEqualTo(258);
    assertThat(response.songs().get(0).albumImageUrl()).isEqualTo("https://img/1");
    assertThat(response.songs().get(1).trackId()).isEqualTo("t2");
  }

  @Test
  @DisplayName("앞뒤 공백을 지운 검색어로 Spotify를 부른다")
  void stripsKeyword() {
    given(spotifyClient.searchTracks("아이유")).willReturn(List.of());

    songSearchService.search("  아이유 ");

    verify(spotifyClient).searchTracks("아이유");
  }

  @Test
  @DisplayName("결과가 없으면 songs는 빈 목록이다")
  void emptyResult() {
    given(spotifyClient.searchTracks("zzzz")).willReturn(List.of());

    assertThat(songSearchService.search("zzzz").songs()).isNotNull().isEmpty();
  }

  @Test
  @DisplayName("앨범 이미지가 없는 곡은 albumImageUrl이 null이다")
  void nullAlbumImage() {
    given(spotifyClient.searchTracks("a"))
        .willReturn(List.of(new SpotifyTrack("t1", "곡", "가수", 100, null)));

    assertThat(songSearchService.search("a").songs().get(0).albumImageUrl()).isNull();
  }

  @Test
  @DisplayName("Spotify가 실패하면 CONCERT_013 예외가 그대로 나간다")
  void propagatesUnavailable() {
    given(spotifyClient.searchTracks("a"))
        .willThrow(new BusinessException(ConcertErrorCode.MUSIC_SEARCH_UNAVAILABLE));

    assertThatThrownBy(() -> songSearchService.search("a"))
        .isInstanceOfSatisfying(
            BusinessException.class,
            e -> assertThat(e.getErrorCode()).isEqualTo(ConcertErrorCode.MUSIC_SEARCH_UNAVAILABLE));
  }
}
