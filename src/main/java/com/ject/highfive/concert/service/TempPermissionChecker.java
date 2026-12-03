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

// 임시 권한 확인 모음 (JECT-248). JECT-72(#58 공통 권한 로직)가 나오면 이 클래스를 통째로 지우고 호출부를 바꾼다.
// 공연이 있는지는 보지 않으니 호출자가 404를 먼저 낸다
@Component
@RequiredArgsConstructor
public class TempPermissionChecker {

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

  // 이 밴드의 현재 대표자만 통과. 없는 밴드·삭제된 밴드·나간 사람·팀원도 "대표자가 아님"으로 403
  public void checkLeader(Long userId, Long bandId) {
    if (!bandMemberRepository.existsByUserIdAndBandIdAndRoleAndStatusAndBandStatus(
        userId, bandId, BandRole.LEADER, BandMemberStatus.ACTIVE, BandStatus.ACTIVE)) {
      throw new BusinessException(AuthErrorCode.FORBIDDEN);
    }
  }

  // 조회 화면의 버튼 표시용 (#34 판매 관리). checkLeader와 같은 기준이지만 막지 않고 true/false만 알려 준다
  public boolean isLeader(Long userId, Long bandId) {
    return bandMemberRepository.existsByUserIdAndBandIdAndRoleAndStatusAndBandStatus(
        userId, bandId, BandRole.LEADER, BandMemberStatus.ACTIVE, BandStatus.ACTIVE);
  }
}
