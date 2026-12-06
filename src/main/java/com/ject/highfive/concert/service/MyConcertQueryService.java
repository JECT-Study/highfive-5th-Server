package com.ject.highfive.concert.service;

import com.ject.highfive.band.entity.Band;
import com.ject.highfive.band.entity.BandMember;
import com.ject.highfive.band.entity.BandMemberStatus;
import com.ject.highfive.band.entity.BandStatus;
import com.ject.highfive.band.repository.BandMemberRepository;
import com.ject.highfive.concert.dto.MyConcertResponse;
import com.ject.highfive.concert.dto.MyConcertType;
import com.ject.highfive.concert.entity.Concert;
import com.ject.highfive.concert.entity.ConcertTeam;
import com.ject.highfive.concert.entity.ConcertTeamStatus;
import com.ject.highfive.concert.repository.ConcertRepository;
import com.ject.highfive.concert.repository.ConcertTeamRepository;
import com.ject.highfive.global.common.response.PageResponse;
import java.time.Clock;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

// 마이페이지 내 공연: 내가 지금 속한 밴드가 참여 중인(주최 포함) 공연.
// 쿼리는 페이지마다 최대 4번: 내 밴드, 공연, 개수(페이지가 덜 차면 생략), 공연별 내 팀
@Service
@Transactional(readOnly = true)
@RequiredArgsConstructor
public class MyConcertQueryService {

  private final BandMemberRepository bandMemberRepository;
  private final ConcertRepository concertRepository;
  private final ConcertTeamRepository concertTeamRepository;
  private final Clock clock;

  public PageResponse<MyConcertResponse> getMyConcerts(
      Long userId, MyConcertType type, int page, int size) {
    Pageable pageable = PageRequest.of(page - 1, size);
    Map<Long, Band> myBands =
        bandMemberRepository
            .findMyBands(userId, BandMemberStatus.ACTIVE, BandStatus.ACTIVE)
            .stream()
            .map(BandMember::getBand)
            .collect(
                Collectors.toMap(
                    Band::getId,
                    Function.identity(),
                    (first, second) -> first,
                    LinkedHashMap::new));
    if (myBands.isEmpty()) {
      return PageResponse.from(Page.empty(pageable));
    }

    LocalDate today = LocalDate.now(clock);
    Page<Concert> concerts =
        type == MyConcertType.ONGOING
            ? concertRepository.findMyOngoing(
                myBands.keySet(), ConcertTeamStatus.JOINED, today, pageable)
            : concertRepository.findMyPast(
                myBands.keySet(), ConcertTeamStatus.JOINED, today, pageable);
    if (concerts.isEmpty()) {
      // 마지막 페이지를 넘긴 요청: 팀을 조회하지 않고 전체 개수만 돌려준다
      return PageResponse.from(new PageImpl<>(List.of(), pageable, concerts.getTotalElements()));
    }

    Map<Long, List<MyConcertResponse.MyBand>> myTeams =
        concertTeamRepository
            .findByConcertIdInAndStatusAndBandIdIn(
                concerts.map(Concert::getId).getContent(),
                ConcertTeamStatus.JOINED,
                myBands.keySet())
            .stream()
            .sorted(Comparator.comparing(ConcertTeam::getId))
            .collect(
                Collectors.groupingBy(
                    team -> team.getConcert().getId(),
                    Collectors.mapping(
                        team ->
                            new MyConcertResponse.MyBand(
                                team.getBandId(), myBands.get(team.getBandId()).getName()),
                        Collectors.toList())));
    return PageResponse.from(
        concerts.map(
            concert ->
                MyConcertResponse.from(
                    concert,
                    myBands.containsKey(concert.getHostBandId()),
                    myTeams.getOrDefault(concert.getId(), List.of()),
                    today)));
  }
}
