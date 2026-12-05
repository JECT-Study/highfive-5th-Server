package com.ject.highfive.concert.service;

import com.ject.highfive.band.entity.BandMemberStatus;
import com.ject.highfive.band.entity.BandRole;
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

// 합동공연 권한 확인. 역할은 별도 테이블 없이 지금 DB 값으로 계산하고, 아니면 AUTH_005(403)
// - 참여 팀 멤버: 살아 있는(ACTIVE) 밴드의 ACTIVE 멤버이고, 그 밴드가 이 공연에 JOINED
// - 대표자: 그 밴드의 현재 LEADER (주최 대표자는 concerts.host_band_id의 대표자)
// 위임·내보내기·탈퇴·팀이 공연에서 빠짐이 바로 반영되도록 캐시하지 않는다.
// 공연이 있는지는 보지 않으니 호출자가 404를 먼저 낸다
@Component
@RequiredArgsConstructor
public class ConcertPermissionChecker {

  private final BandMemberRepository bandMemberRepository;
  private final ConcertTeamRepository concertTeamRepository;

  // 참여 팀 멤버만 통과. 돌려주는 값은 사용자가 속한 밴드 중 이 공연의 참여 팀인 밴드 id
  public Set<Long> checkParticipant(Long concertId, Long userId) {
    Set<Long> participating = participantBandIds(concertId, userId);
    if (participating.isEmpty()) {
      throw new BusinessException(AuthErrorCode.FORBIDDEN);
    }
    return participating;
  }

  // checkParticipant와 같은 기준이지만 막지 않는다. 참여 팀 멤버가 아니면 빈 집합
  public Set<Long> participantBandIds(Long concertId, Long userId) {
    if (userId == null) {
      return Set.of();
    }
    Set<Long> myBandIds =
        bandMemberRepository.findBandIdsByUserIdAndStatusAndBandStatus(
            userId, BandMemberStatus.ACTIVE, BandStatus.ACTIVE);
    if (myBandIds.isEmpty()) {
      return Set.of();
    }
    return concertTeamRepository
        .findByConcertIdAndStatusAndBandIdIn(concertId, ConcertTeamStatus.JOINED, myBandIds)
        .stream()
        .map(ConcertTeam::getBandId)
        .collect(Collectors.toUnmodifiableSet());
  }

  // 이 밴드의 현재 대표자만 통과. 없는 밴드·삭제된 밴드·나간 사람·팀원도 "대표자가 아님"으로 403
  public void checkLeader(Long userId, Long bandId) {
    if (!isLeader(userId, bandId)) {
      throw new BusinessException(AuthErrorCode.FORBIDDEN);
    }
  }

  // 조회 화면의 버튼 표시용. checkLeader와 같은 기준이지만 막지 않고 true/false만 알려 준다
  public boolean isLeader(Long userId, Long bandId) {
    return bandMemberRepository.existsByUserIdAndBandIdAndRoleAndStatusAndBandStatus(
        userId, bandId, BandRole.LEADER, BandMemberStatus.ACTIVE, BandStatus.ACTIVE);
  }
}
