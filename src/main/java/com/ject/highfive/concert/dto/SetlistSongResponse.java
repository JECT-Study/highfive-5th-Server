package com.ject.highfive.concert.dto;

import com.ject.highfive.concert.entity.SetlistItem;
import com.ject.highfive.concert.entity.SetlistSongType;
import io.swagger.v3.oas.annotations.media.Schema;

public record SetlistSongResponse(
    SetlistSongType type,
    @Schema(description = "ORIGINAL이면 null") String trackId,
    String songTitle,
    @Schema(description = "ORIGINAL은 입력한 글자 그대로. 비워 뒀으면 null") String artist,
    @Schema(description = "곡 길이(초). 자작곡은 비워 둘 수 있어 null 가능") Integer durationSeconds,
    @Schema(description = "SEARCHED의 앨범 이미지 주소. 없으면 null") String albumImageUrl,
    @Schema(description = "음악 앱 링크. 서버가 trackId로 만든다. ORIGINAL이면 null") String externalUrl) {

  private static final String SPOTIFY_TRACK_URL = "https://open.spotify.com/track/";

  public static SetlistSongResponse from(SetlistItem item) {
    return new SetlistSongResponse(
        item.getSongType(),
        item.getTrackId(),
        item.getSongTitle(),
        item.getArtist(),
        item.getDurationSeconds(),
        item.getAlbumImageUrl(),
        item.getTrackId() == null ? null : SPOTIFY_TRACK_URL + item.getTrackId());
  }
}
