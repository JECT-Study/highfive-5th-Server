package com.ject.highfive.concert.dto;

import com.ject.highfive.concert.entity.Concert;
import com.ject.highfive.concert.entity.ConcertStatus;
import com.ject.highfive.concert.entity.Genre;
import com.ject.highfive.recruit.entity.RecruitPost;
import com.ject.highfive.recruit.entity.RecruitPostStatus;
import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;

public record ConcertDetailResponse(
    Long concertId,
    String title,
    List<Genre> genres,
    @Schema(description = "장르 기타(ETC)의 직접 입력 값. ETC가 없거나 값이 없으면 null", nullable = true)
        String genreCustomName,
    int recruitTeamCount,
    LocalDate performDate,
    LocalTime startTime,
    LocalTime endTime,
    String place,
    String address,
    String region,
    @Schema(description = "장소 위도. 장소가 미정이면 null", nullable = true) BigDecimal latitude,
    @Schema(description = "장소 경도. 장소가 미정이면 null", nullable = true) BigDecimal longitude,
    Integer rentalFee,
    String posterImageUrl,
    ConcertStatus status,
    Long hostBandId,
    @Schema(description = "이 공연에 참여 중인 내 밴드들. 오름차순") List<Long> myBandIds,
    MyPermissions myPermissions,
    @Schema(description = "공고가 없거나 삭제됐으면 null") Recruitment recruitment,
    @Schema(description = "수정할 때마다 1씩 오른다. 수정 요청에 그대로 보낸다") Long version,
    LocalDateTime updatedAt) {

  // recruitPost는 없을 수 있다(null). 오늘은 서비스가 한 번만 구해 넘긴다
  public static ConcertDetailResponse from(
      Concert concert,
      List<Long> myBandIds,
      MyPermissions myPermissions,
      RecruitPost recruitPost,
      int joinedTeamCount,
      LocalDate today) {
    return new ConcertDetailResponse(
        concert.getId(),
        concert.getTitle(),
        List.copyOf(concert.getGenres()),
        concert.getGenreCustomName(),
        concert.getRecruitTeamCount(),
        concert.getPerformDate(),
        concert.getStartTime(),
        concert.getEndTime(),
        concert.getPlace(),
        concert.getAddress(),
        concert.getRegion(),
        concert.getLatitude(),
        concert.getLongitude(),
        concert.getRentalFee(),
        concert.getPosterImageUrl(),
        concert.getStatus(),
        concert.getHostBandId(),
        myBandIds,
        myPermissions,
        recruitPost == null
            ? null
            : Recruitment.from(recruitPost, concert.getRecruitTeamCount(), joinedTeamCount, today),
        concert.getVersion(),
        concert.getUpdatedAt());
  }

  @Schema(description = "내 역할. 공연이 끝났는지와 상관없이 지금 밴드의 대표자인지만 본다")
  public record MyPermissions(
      @Schema(description = "주최 밴드의 대표자인가") boolean isHostLeader,
      @Schema(description = "이 공연에 참여 중인 내 밴드 중 한 곳이라도 대표자인가. 주최 대표자도 true")
          boolean isTeamLeader) {}

  public record Recruitment(
      Long recruitPostId,
      @Schema(description = "마감일이 지났거나 직접 마감하면 CLOSED") RecruitPostStatus status,
      LocalDate deadline,
      @Schema(description = "합류한 팀 수(주최 팀 제외)") int joinedTeamCount,
      @Schema(description = "모집 팀 수(주최 팀 제외). 최상위 recruitTeamCount와 같은 값") int recruitTeamCount,
      @Schema(description = "안 읽은 문의 수. 문의 채팅 확정 전이라 지금은 항상 0") int newInquiryCount) {

    static Recruitment from(
        RecruitPost post, int recruitTeamCount, int joinedTeamCount, LocalDate today) {
      return new Recruitment(
          post.getId(),
          post.isClosed(today) ? RecruitPostStatus.CLOSED : RecruitPostStatus.RECRUITING,
          post.getDeadline(),
          joinedTeamCount,
          recruitTeamCount,
          // TODO: 문의 채팅(#19) 구조 확정 뒤 안 읽은 문의 수를 센다
          0);
    }
  }
}
