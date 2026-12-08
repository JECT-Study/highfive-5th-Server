package com.ject.highfive.concert.dto;

import com.ject.highfive.band.entity.Band;
import com.ject.highfive.band.entity.BandGenre;
import com.ject.highfive.concert.entity.SetlistItem;
import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;

public record SetlistResponse(
    @Schema(description = "이 팀이 주최 팀인가") boolean isHost,
    @Schema(description = "내가 이 밴드의 멤버이고 공연이 끝나지 않았는가. true면 앱이 편집·곡 추가 버튼을 보인다") boolean canEdit,
    LineupResponse.BandInfo band,
    @Schema(description = "곡 순서대로. 없으면 빈 배열") List<SetlistSongResponse> songs) {

  public static SetlistResponse from(
      boolean isHost,
      boolean canEdit,
      Band band,
      List<BandGenre> genres,
      int memberCount,
      List<SetlistItem> items) {
    return new SetlistResponse(
        isHost,
        canEdit,
        LineupResponse.BandInfo.from(band, genres, memberCount),
        items.stream().map(SetlistSongResponse::from).toList());
  }
}
