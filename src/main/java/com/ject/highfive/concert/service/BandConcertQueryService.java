package com.ject.highfive.concert.service;

import com.ject.highfive.band.entity.BandStatus;
import com.ject.highfive.band.exception.BandErrorCode;
import com.ject.highfive.band.repository.BandRepository;
import com.ject.highfive.concert.dto.BandConcertListResponse;
import com.ject.highfive.concert.dto.BandConcertListResponse.BandConcert;
import com.ject.highfive.concert.entity.Concert;
import com.ject.highfive.concert.entity.ConcertTeamStatus;
import com.ject.highfive.concert.repository.ConcertRepository;
import com.ject.highfive.concert.repository.ConcertTeamRepository;
import com.ject.highfive.concert.repository.JoinedTeamCount;
import com.ject.highfive.global.exception.BusinessException;
import java.time.Clock;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

// 밴드 프로필의 "우리 밴드 공연": 이 밴드가 주최·참여 중인 끝나지 않은 공연.
// 로그인한 회원이면 누구나 볼 수 있고, 쿼리는 최대 3번(밴드 확인, 공연 목록, 공연별 팀 수)
@Service
@Transactional(readOnly = true)
@RequiredArgsConstructor
public class BandConcertQueryService {

  private final BandRepository bandRepository;
  private final ConcertRepository concertRepository;
  private final ConcertTeamRepository concertTeamRepository;
  private final Clock clock;

  public BandConcertListResponse getBandConcerts(Long bandId) {
    bandRepository
        .findByIdAndStatus(bandId, BandStatus.ACTIVE)
        .orElseThrow(() -> new BusinessException(BandErrorCode.BAND_NOT_FOUND));

    LocalDate today = LocalDate.now(clock);
    List<Concert> concerts =
        concertRepository.findOngoingByBandId(bandId, ConcertTeamStatus.JOINED, today);
    if (concerts.isEmpty()) {
      return new BandConcertListResponse(List.of());
    }

    Map<Long, Integer> teamCounts =
        concertTeamRepository
            .countTeamsByConcertIds(
                concerts.stream().map(Concert::getId).toList(), ConcertTeamStatus.JOINED)
            .stream()
            .collect(
                Collectors.toMap(
                    JoinedTeamCount::getConcertId, count -> count.getJoinedTeamCount().intValue()));

    List<BandConcert> items =
        concerts.stream()
            .map(
                concert ->
                    BandConcert.of(
                        concert,
                        bandId.equals(concert.getHostBandId()),
                        teamCounts.getOrDefault(concert.getId(), 0)))
            .toList();
    return new BandConcertListResponse(items);
  }
}
