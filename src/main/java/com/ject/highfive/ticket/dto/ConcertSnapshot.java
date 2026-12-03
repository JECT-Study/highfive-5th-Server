package com.ject.highfive.ticket.dto;

import com.ject.highfive.concert.entity.Genre;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;

// 페이지를 만든 시점의 공연 정보 (#31). ticket_pages.concert_snapshot에 JSON으로 저장한다.
// 필드를 바꾸면 이미 저장된 JSON도 읽혀야 하므로 지우지 말고 추가만 한다
public record ConcertSnapshot(
    String title,
    List<Genre> genres,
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

  public record Song(String title, String artist) {}
}
