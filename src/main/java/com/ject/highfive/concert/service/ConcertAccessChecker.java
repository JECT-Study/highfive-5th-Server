package com.ject.highfive.concert.service;

import com.ject.highfive.band.entity.BandMemberStatus;
import com.ject.highfive.band.entity.BandStatus;
import com.ject.highfive.band.repository.BandMemberRepository;
import com.ject.highfive.concert.entity.ConcertTeam;
import com.ject.highfive.concert.entity.ConcertTeamStatus;
import com.ject.highfive.concert.repository.ConcertTeamRepository;
import com.ject.highfive.global.exception.AuthErrorCode;
import com.ject.highfive.global.exception.BusinessException;
import java.util.Set;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

// 합동공연 페이지 API의 "참여 팀 멤버만" 검사. 공연이 있는지는 보지 않으니 호출자가 404를 먼저 낸다.
// JECT-72 공통 권한 로직이 나오면 교체
@Component
@RequiredArgsConstructor
public class ConcertAccessChecker {

  private final BandMemberRepository bandMemberRepository;
  private final ConcertTeamRepository concertTeamRepository;

  // 사용자가 속한 밴드 중 이 공연의 JOINED 참여 팀인 밴드 id. 하나도 없으면 참여 팀 멤버가 아니다
  public Set<Long> findParticipantBandIds(Long concertId, Long userId) {
    Set<Long> myBandIds =
        bandMemberRepository.findBandIdsByUserIdAndStatusAndBandStatus(
            userId, BandMemberStatus.ACTIVE, BandStatus.ACTIVE);
    if (myBandIds.isEmpty()) {
      throw new BusinessException(AuthErrorCode.FORBIDDEN);
    }
    Set<Long> participating =
        concertTeamRepository
            .findByConcertIdAndStatusAndBandIdIn(concertId, ConcertTeamStatus.JOINED, myBandIds)
            .stream()
            .map(ConcertTeam::getBandId)
            .collect(Collectors.toUnmodifiableSet());
    if (participating.isEmpty()) {
      throw new BusinessException(AuthErrorCode.FORBIDDEN);
    }
    return participating;
  }
}
