package com.ject.highfive.band.service;

import com.ject.highfive.band.dto.BandProfileResponse;
import com.ject.highfive.band.entity.BandMember;
import com.ject.highfive.band.entity.BandStatus;
import com.ject.highfive.band.exception.BandErrorCode;
import com.ject.highfive.band.repository.BandMemberRepository;
import com.ject.highfive.band.repository.BandRepository;
import com.ject.highfive.global.exception.AuthErrorCode;
import com.ject.highfive.global.exception.BusinessException;
import java.time.Clock;
import java.time.LocalDateTime;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

// 팀원 관리 (#50·#51): 대표자 위임과 팀원 내보내기. 둘 다 그 밴드의 지금 대표자만 할 수 있다
@Service
@RequiredArgsConstructor
public class BandTeamService {

  private final BandRepository bandRepository;
  private final BandMemberRepository bandMemberRepository;
  private final BandProfileService bandProfileService;
  private final ApplicationEventPublisher eventPublisher;
  private final Clock clock;

  // 선택한 팀원에게 대표자를 넘기고 지금 대표자는 팀원이 된다. 응답은 바뀐 밴드 프로필
  @Transactional
  public BandProfileResponse delegateLeader(Long userId, Long bandId, Long nextLeaderUserId) {
    BandMember leader = lockAndGetLeader(userId, bandId);
    BandMember nextLeader = activeMemberToManage(userId, bandId, nextLeaderUserId);
    leader.handOverLeaderTo(nextLeader);
    eventPublisher.publishEvent(
        new BandLeaderDelegatedEvent(bandId, userId, nextLeaderUserId, LocalDateTime.now(clock)));
    return bandProfileService.getProfile(userId, bandId);
  }

  // 팀원을 밴드에서 내보낸다(LEFT). 공연·채팅 권한은 소속으로 판단하므로 함께 빠진다
  @Transactional
  public BandProfileResponse removeMember(Long userId, Long bandId, Long memberUserId) {
    lockAndGetLeader(userId, bandId);
    BandMember member = activeMemberToManage(userId, bandId, memberUserId);
    LocalDateTime now = LocalDateTime.now(clock);
    member.removeFromBand(now);
    eventPublisher.publishEvent(new BandMemberRemovedEvent(bandId, memberUserId, userId, now));
    return bandProfileService.getProfile(userId, bandId);
  }

  // 밴드 행을 잠가 같은 밴드의 위임·내보내기를 차례대로 처리한다 (동시에 두 번 위임해 대표자가 둘이 되는 것 방지).
  // 잠근 뒤에 대표자인지 보므로, 먼저 끝난 위임으로 대표자가 아니게 된 요청은 AUTH_005가 된다.
  // findForUpdate는 반드시 트랜잭션의 첫 SQL이어야 한다. 앞에 일반 SELECT가 있으면 MySQL REPEATABLE READ
  // 스냅샷이 락 전에 고정되어, 먼저 끝난 위임을 못 보고 대표자가 둘이 될 수 있다
  private BandMember lockAndGetLeader(Long userId, Long bandId) {
    bandRepository
        .findForUpdate(bandId, BandStatus.ACTIVE)
        .orElseThrow(() -> new BusinessException(BandErrorCode.BAND_NOT_FOUND));
    // TODO: 가입 중(PENDING, 약관·프로필 미완료)·탈퇴 회원 차단 (결정 #53 FE 확인 후 공통 가드로 일괄 적용).
    // 회원 조회는 위 락 뒤에 두거나 트랜잭션 밖 공통 가드로 처리한다
    return bandMemberRepository
        .findByBandIdAndUserId(bandId, userId)
        .filter(BandMember::isActiveLeader)
        .orElseThrow(() -> new BusinessException(AuthErrorCode.FORBIDDEN));
  }

  // 위임·내보내기 대상: 자기 자신이 아니고, 이 밴드에 지금 소속된 팀원
  private BandMember activeMemberToManage(Long userId, Long bandId, Long targetUserId) {
    if (userId.equals(targetUserId)) {
      throw new BusinessException(BandErrorCode.CANNOT_TARGET_SELF);
    }
    return bandMemberRepository
        .findByBandIdAndUserId(bandId, targetUserId)
        .filter(BandMember::isActive)
        .orElseThrow(() -> new BusinessException(BandErrorCode.MEMBER_NOT_FOUND));
  }
}
