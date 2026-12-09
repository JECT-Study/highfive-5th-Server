package com.ject.highfive.recruit.dto;

import com.ject.highfive.band.entity.Band;
import com.ject.highfive.band.entity.BandGenre;
import com.ject.highfive.code.entity.GenreCode;
import com.ject.highfive.concert.entity.Concert;
import com.ject.highfive.concert.entity.ConcertTeam;
import com.ject.highfive.concert.entity.Genre;
import com.ject.highfive.concert.entity.SetlistItem;
import com.ject.highfive.recruit.entity.RecruitPost;
import com.ject.highfive.recruit.entity.RecruitPostStatus;
import com.ject.highfive.recruit.entity.TeamType;
import com.ject.highfive.recruit.entity.WantedCareerLevel;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.Map;

public record RecruitPostDetailResponse(
    Long recruitPostId,
    @Schema(description = "마감일이 지났거나 직접 마감하면 CLOSED") RecruitPostStatus status,
    LocalDate deadline,
    WantedCareerLevel wantedCareerLevel,
    List<TeamType> teamTypes,
    String description,
    @Schema(description = "합류한 팀 수(주최 팀 제외)") int joinedTeamCount,
    @Schema(description = "모집 팀 수(주최 팀 제외)") int recruitTeamCount,
    ConcertInfo concert,
    @Schema(description = "주최 팀 + 합류한 팀. 라인업 순서") List<TeamInfo> teams,
    boolean isFavorite,
    @Schema(description = "내가 주최 밴드의 대표자인 공고. 마감돼도 true") boolean isMine,
    @Schema(description = "문의하기 버튼 활성 여부. 마감되지 않았고 내가 주최 밴드 팀원이 아닐 때만 true") boolean canInquire) {

  // teams는 라인업 순서로 정렬된 JOINED 팀, bands는 그중 살아 있는 밴드. 삭제된 밴드의 팀은 teams에서 빼지만
  // 합류 팀 수는 concert_teams 기준으로 센다
  public static RecruitPostDetailResponse from(
      RecruitPost post,
      List<ConcertTeam> teams,
      Map<Long, Band> bands,
      Map<Long, List<BandGenre>> bandGenres,
      Map<Long, Integer> memberCounts,
      Map<Long, List<SetlistItem>> setlists,
      boolean favorite,
      boolean mine,
      boolean hostMember,
      LocalDate today) {
    Concert concert = post.getConcert();
    Long hostBandId = concert.getHostBandId();
    boolean closed = post.isClosed(today);
    int joinedTeamCount =
        (int) teams.stream().filter(team -> !team.getBandId().equals(hostBandId)).count();
    List<TeamInfo> teamInfos =
        teams.stream()
            .filter(team -> bands.containsKey(team.getBandId()))
            .map(
                team ->
                    TeamInfo.from(
                        bands.get(team.getBandId()),
                        bandGenres.getOrDefault(team.getBandId(), List.of()),
                        memberCounts.getOrDefault(team.getBandId(), 0),
                        setlists.getOrDefault(team.getId(), List.of()),
                        team.getBandId().equals(hostBandId)))
            .toList();
    return new RecruitPostDetailResponse(
        post.getId(),
        closed ? RecruitPostStatus.CLOSED : RecruitPostStatus.RECRUITING,
        post.getDeadline(),
        post.getWantedCareerLevel(),
        List.copyOf(post.getTeamTypes()),
        post.getDescription(),
        joinedTeamCount,
        concert.getRecruitTeamCount(),
        ConcertInfo.from(concert),
        teamInfos,
        favorite,
        mine,
        !closed && !hostMember);
  }

  public record ConcertInfo(
      Long concertId,
      String title,
      List<Genre> genres,
      @Schema(description = "장르 기타(ETC)의 직접 입력 값. ETC가 없거나 값이 없으면 null", nullable = true)
          String genreCustomName,
      LocalDate performDate,
      LocalTime startTime,
      LocalTime endTime,
      String place,
      String address,
      String region,
      Integer rentalFee,
      String posterImageUrl) {

    static ConcertInfo from(Concert concert) {
      return new ConcertInfo(
          concert.getId(),
          concert.getTitle(),
          List.copyOf(concert.getGenres()),
          concert.getGenreCustomName(),
          concert.getPerformDate(),
          concert.getStartTime(),
          concert.getEndTime(),
          concert.getPlace(),
          concert.getAddress(),
          concert.getRegion(),
          concert.getRentalFee(),
          concert.getPosterImageUrl());
    }
  }

  public record TeamInfo(
      boolean isHost,
      BandInfo band,
      @Schema(description = "셋리스트. 곡 순서대로. 비면 빈 목록") List<SetlistSong> setlist) {

    static TeamInfo from(
        Band band, List<BandGenre> genres, int memberCount, List<SetlistItem> items, boolean host) {
      return new TeamInfo(
          host,
          BandInfo.from(band, genres, memberCount),
          items.stream().map(SetlistSong::from).toList());
    }
  }

  @Schema(name = "RecruitPostDetailResponseBandInfo")
  public record BandInfo(
      Long bandId,
      String name,
      String profileImageUrl,
      List<GenreCode> genres,
      @Schema(description = "밴드 장르 기타(ETC)의 직접 입력 값. 없으면 null", nullable = true)
          String genreCustomName,
      @Schema(description = "지금 합류한(ACTIVE) 팀원 수") int memberCount) {

    static BandInfo from(Band band, List<BandGenre> genres, int memberCount) {
      return new BandInfo(
          band.getId(),
          band.getName(),
          band.getProfileImageUrl(),
          BandGenre.codesOf(genres),
          BandGenre.customNameOf(genres),
          memberCount);
    }
  }

  public record SetlistSong(String songTitle, String artist) {

    static SetlistSong from(SetlistItem item) {
      return new SetlistSong(item.getSongTitle(), item.getArtist());
    }
  }
}
