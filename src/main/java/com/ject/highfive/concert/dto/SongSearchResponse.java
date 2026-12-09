package com.ject.highfive.concert.dto;

import com.ject.highfive.concert.music.SpotifyTrack;
import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;

public record SongSearchResponse(List<Song> songs) {

  public static SongSearchResponse from(List<SpotifyTrack> tracks) {
    return new SongSearchResponse(tracks.stream().map(Song::from).toList());
  }

  @Schema(name = "SongSearchResponseSong")
  public record Song(
      String trackId, String songTitle, String artist, int durationSeconds, String albumImageUrl) {

    static Song from(SpotifyTrack track) {
      return new Song(
          track.trackId(),
          track.songTitle(),
          track.artist(),
          track.durationSeconds(),
          track.albumImageUrl());
    }
  }
}
