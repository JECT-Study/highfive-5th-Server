package com.ject.highfive.concert.dto;

import com.ject.highfive.band.entity.Band;
import com.ject.highfive.band.entity.BandGenre;
import com.ject.highfive.code.entity.GenreCode;
import com.ject.highfive.concert.entity.Concert;
import com.ject.highfive.concert.entity.ConcertTeam;
import com.ject.highfive.concert.entity.SetlistItem;
import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;
import java.util.Map;

public record LineupResponse(
    @Schema(description = "참여 팀. 공연 순서대로. 삭제된 밴드의 팀은 없다") List<TeamEntry> teams,
    @Schema(description = "아직 모집 중인 자리 수. 삭제된 밴드의 팀도 합류한 것으로 센다") int emptySlotCount) {

  private static final int PREVIEW_SIZE = 3;

  // teams는 삭제된 밴드의 팀까지 든 전체 JOINED 목록이다. 거르기 전 목록으로 빈 자리를 센다
  public static LineupResponse from(
      Concert concert,
      List<ConcertTeam> teams,
      Map<Long, Band> bands,
      Map<Long, List<BandGenre>> genres,
      Map<Long, Integer> memberCounts,
      Map<Long, List<SetlistItem>> setlists) {
    Long hostBandId = concert.getHostBandId();
    int guestCount = (int) teams.stream().filter(team -> !isHost(team, hostBandId)).count();
    List<TeamEntry> entries =
        teams.stream()
            .filter(team -> bands.containsKey(team.getBandId()))
            .map(
                team ->
                    TeamEntry.from(
                        team,
                        bands.get(team.getBandId()),
                        genres.getOrDefault(team.getBandId(), List.of()),
                        memberCounts.getOrDefault(team.getBandId(), 0),
                        setlists.getOrDefault(team.getId(), List.of()),
                        isHost(team, hostBandId)))
            .toList();
    return new LineupResponse(entries, Math.max(0, concert.getRecruitTeamCount() - guestCount));
  }

  private static boolean isHost(ConcertTeam team, Long hostBandId) {
    return team.getBandId().equals(hostBandId);
  }

  public record TeamEntry(
      Long concertTeamId,
      @Schema(description = "공연 순서. 아직 정해지지 않은 팀은 null") Integer lineupOrder,
      boolean isHost,
      BandInfo band,
      @Schema(description = "셋리스트 앞 3곡의 제목. 없으면 빈 배열") List<String> setlistPreview,
      @Schema(description = "셋리스트 전체 곡 수") int setlistTotalCount) {

    static TeamEntry from(
        ConcertTeam team,
        Band band,
        List<BandGenre> genres,
        int memberCount,
        List<SetlistItem> setlist,
        boolean host) {
      return new TeamEntry(
          team.getId(),
          team.getLineupOrder(),
          host,
          BandInfo.from(band, genres, memberCount),
          setlist.stream().limit(PREVIEW_SIZE).map(SetlistItem::getSongTitle).toList(),
          setlist.size());
    }
  }

  @Schema(name = "LineupResponseBandInfo")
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
}
