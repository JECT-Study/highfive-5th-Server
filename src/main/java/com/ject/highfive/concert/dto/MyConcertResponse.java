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
    @Schema(description = "포스터 주소. 없으면 null", nullable = true) String posterImageUrl,
    @Schema(description = "공연 날짜. 미정이면 null", nullable = true) LocalDate performDate,
    @Schema(description = "시작 시간. 미정이면 null", nullable = true) LocalTime startTime,
    @Schema(description = "공연 지역. 미정이면 null", nullable = true) String region,
    @Schema(description = "공연 장소. 미정이면 null", nullable = true) String place,
    @Schema(description = "준비 중(PREPARING) / 티켓 판매 중(SELLING) / 끝남(ENDED, 공연 날짜 다음 날부터)")
        ConcertStatus status,
    @Schema(description = "내 밴드가 주최한 공연인지") boolean isHost,
    @Schema(description = "이 공연에 참여 중인 내 밴드. 두 팀으로 참여하면 둘 다") List<MyBand> myBands) {

  @Schema(name = "MyConcertResponseMyBand")
  public record MyBand(Long bandId, String name) {}

  // 공연 행의 status는 ENDED로 바뀌지 않아, 끝난 공연은 날짜로 계산해 ENDED로 내려준다
  public static MyConcertResponse from(
      Concert concert, boolean isHost, List<MyBand> myBands, LocalDate today) {
    return new MyConcertResponse(
        concert.getId(),
        concert.getTitle(),
        concert.getPosterImageUrl(),
        concert.getPerformDate(),
        concert.getStartTime(),
        concert.getRegion(),
        concert.getPlace(),
        concert.hasEnded(today) ? ConcertStatus.ENDED : concert.getStatus(),
        isHost,
        myBands);
  }
}
