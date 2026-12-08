package com.ject.highfive.concert.dto;

import com.ject.highfive.concert.entity.Concert;
import com.ject.highfive.concert.entity.ConcertStatus;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;

// 밴드 프로필의 "우리 밴드 공연" 목록
public record BandConcertListResponse(
    @Schema(description = "이 밴드가 주최·참여 중인 끝나지 않은 공연 (가까운 날짜 순, 미정은 맨 뒤). 없으면 빈 배열")
        List<BandConcert> concerts) {

  public record BandConcert(
      Long concertId,
      String title,
      @Schema(description = "포스터 주소. 없으면 null", nullable = true) String posterImageUrl,
      @Schema(description = "공연 날짜. 미정이면 null", nullable = true) LocalDate performDate,
      @Schema(description = "시작 시간. 미정이면 null", nullable = true) LocalTime startTime,
      @Schema(description = "공연 지역. 미정이면 null", nullable = true) String region,
      @Schema(description = "준비 중(PREPARING) / 티켓 판매 중(SELLING)") ConcertStatus status,
      @Schema(description = "이 밴드가 주최한 공연인지") boolean isHost,
      @Schema(description = "이 공연에 참여 중인 팀 수 (주최 팀 포함)") int teamCount) {

    public static BandConcert of(Concert concert, boolean isHost, int teamCount) {
      return new BandConcert(
          concert.getId(),
          concert.getTitle(),
          concert.getPosterImageUrl(),
          concert.getPerformDate(),
          concert.getStartTime(),
          concert.getRegion(),
          concert.getStatus(),
          isHost,
          teamCount);
    }
  }
}
