package com.ject.highfive.ticket.service;

import com.ject.highfive.band.entity.Band;
import com.ject.highfive.band.entity.BandStatus;
import com.ject.highfive.band.repository.BandRepository;
import com.ject.highfive.concert.entity.Concert;
import com.ject.highfive.concert.entity.ConcertTeam;
import com.ject.highfive.concert.entity.ConcertTeamStatus;
import com.ject.highfive.concert.entity.SetlistItem;
import com.ject.highfive.concert.entity.SetlistSongType;
import com.ject.highfive.concert.repository.ConcertTeamRepository;
import com.ject.highfive.concert.repository.SetlistItemRepository;
import com.ject.highfive.ticket.dto.ConcertSnapshot;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

// 공연 정보를 JSON 문자열로 바꾸고 다시 읽는다. 라인업 읽는 방식은 ConcertQueryService.getLineup과 같다
@Component
@RequiredArgsConstructor
public class ConcertSnapshotMapper {

  private final ConcertTeamRepository concertTeamRepository;
  private final BandRepository bandRepository;
  private final SetlistItemRepository setlistItemRepository;
  private final JsonMapper jsonMapper;

  public String write(Concert concert) {
    return jsonMapper.writeValueAsString(snapshotOf(concert));
  }

  public ConcertSnapshot read(String json) {
    return jsonMapper.readValue(json, ConcertSnapshot.class);
  }

  private ConcertSnapshot snapshotOf(Concert concert) {
    List<ConcertTeam> teams =
        concertTeamRepository.findLineup(concert.getId(), ConcertTeamStatus.JOINED);
    Map<Long, Band> bands =
        bandRepository
            .findAllByIdInAndStatus(
                teams.stream().map(ConcertTeam::getBandId).toList(), BandStatus.ACTIVE)
            .stream()
            .collect(Collectors.toMap(Band::getId, Function.identity()));
    // 삭제된 밴드의 팀은 라인업처럼 뺀다
    List<ConcertTeam> shown =
        teams.stream().filter(team -> bands.containsKey(team.getBandId())).toList();
    Map<Long, List<SetlistItem>> setlists =
        setlistItemRepository
            .findByConcertTeamIdInOrderByConcertTeamIdAscPlayOrderAsc(
                shown.stream().map(ConcertTeam::getId).toList())
            .stream()
            .collect(Collectors.groupingBy(SetlistItem::getConcertTeamId));

    List<ConcertSnapshot.Team> teamSnapshots =
        shown.stream()
            .map(
                team ->
                    new ConcertSnapshot.Team(
                        team.getBandId(),
                        bands.get(team.getBandId()).getName(),
                        team.getLineupOrder(),
                        setlists.getOrDefault(team.getId(), List.of()).stream()
                            .map(
                                song ->
                                    new ConcertSnapshot.Song(
                                        song.getSongTitle(), song.getArtist(), song.getSongType()))
                            .toList()))
            .toList();

    return new ConcertSnapshot(
        concert.getTitle(),
        List.copyOf(concert.getGenres()),
        concert.getGenreCustomName(),
        concert.getPerformDate(),
        concert.getStartTime(),
        concert.getEndTime(),
        concert.getRegion(),
        concert.getPlace(),
        concert.getAddress(),
        concert.getPosterImageUrl(),
        teamSnapshots);
  }

  // 공연이 끝나면 Spotify 곡 정보를 지운다(D19). 종류를 모르는(type이 null) 기존 곡은 남긴다
  public String withoutSearchedSongs(String json) {
    ConcertSnapshot snapshot = read(json);
    List<ConcertSnapshot.Team> teams =
        snapshot.teams().stream()
            .map(
                team ->
                    new ConcertSnapshot.Team(
                        team.bandId(),
                        team.bandName(),
                        team.lineupOrder(),
                        team.setlist().stream()
                            .filter(song -> song.type() != SetlistSongType.SEARCHED)
                            .toList()))
            .toList();
    return jsonMapper.writeValueAsString(
        new ConcertSnapshot(
            snapshot.title(),
            snapshot.genres(),
            snapshot.genreCustomName(),
            snapshot.performDate(),
            snapshot.startTime(),
            snapshot.endTime(),
            snapshot.region(),
            snapshot.place(),
            snapshot.address(),
            snapshot.posterImageUrl(),
            teams));
  }
}
