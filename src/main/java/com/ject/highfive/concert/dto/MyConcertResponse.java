package com.ject.highfive.concert.dto;

import com.ject.highfive.concert.entity.Concert;
import com.ject.highfive.concert.entity.ConcertStatus;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;

// 마이페이지 내 공연 카드
public record MyConcertResponse(
    Long concertId,
    String title,
    @Schema(description = "포스터 주소. 없으면 null") String posterImageUrl,
    @Schema(description = "공연 날짜. 미정이면 null") LocalDate performDate,
    @Schema(description = "시작 시간. 미정이면 null") LocalTime startTime,
    @Schema(description = "공연 장소. 미정이면 null") String place,
    @Schema(description = "준비 중(PREPARING) / 티켓 판매 중(SELLING)") ConcertStatus status,
    @Schema(description = "내 밴드가 주최한 공연인지") boolean isHost,
    @Schema(description = "이 공연에 참여 중인 내 밴드. 두 팀으로 참여하면 둘 다") List<MyBand> myBands) {

  public record MyBand(Long bandId, String name) {}

  public static MyConcertResponse from(Concert concert, boolean isHost, List<MyBand> myBands) {
    return new MyConcertResponse(
        concert.getId(),
        concert.getTitle(),
        concert.getPosterImageUrl(),
        concert.getPerformDate(),
        concert.getStartTime(),
        concert.getPlace(),
        concert.getStatus(),
        isHost,
        myBands);
  }
}
