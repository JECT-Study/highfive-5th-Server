package com.ject.highfive.ticket.dto;

import com.ject.highfive.concert.entity.Genre;
import com.ject.highfive.concert.entity.SetlistSongType;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;

// 페이지를 만든 시점의 공연 정보 (#31). ticket_pages.concert_snapshot에 JSON으로 저장한다.
// 필드를 바꾸면 이미 저장된 JSON도 읽혀야 하므로 지우지 말고 추가만 한다
public record ConcertSnapshot(
    String title,
    List<Genre> genres,
    @Schema(description = "장르 기타(ETC)의 직접 입력 값. ETC가 없거나 값이 없으면 null", nullable = true)
        String genreCustomName,
    LocalDate performDate,
    LocalTime startTime,
    LocalTime endTime,
    String region,
    String place,
    String address,
    String posterImageUrl,
    List<Team> teams) {

  public LocalDateTime performStartAt() {
    return performDate.atTime(startTime);
  }

  public record Team(Long bandId, String bandName, Integer lineupOrder, List<Song> setlist) {}

  // type은 JECT-234에서 더했다. 그 전에 저장된 JSON에는 없어 null로 읽힌다(공연 종료 후 삭제는 null 곡을 지우지 않는다)
  @Schema(name = "ConcertSnapshotSong")
  public record Song(String title, String artist, SetlistSongType type) {}
}
