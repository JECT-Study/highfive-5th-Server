package com.ject.highfive.notification.service;

import com.ject.highfive.band.entity.BandMemberStatus;
import com.ject.highfive.band.entity.BandStatus;
import com.ject.highfive.band.repository.BandMemberRepository;
import com.ject.highfive.concert.entity.ConcertTeam;
import com.ject.highfive.concert.entity.ConcertTeamStatus;
import com.ject.highfive.concert.repository.ConcertTeamRepository;
import com.ject.highfive.concert.service.ConcertPermissionChecker;
import com.ject.highfive.feed.entity.FeedVisibility;
import com.ject.highfive.ticket.entity.TicketPage;
import com.ject.highfive.ticket.service.AccountOwnerReader;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

// 알림 받는 사람을 지금 DB 값으로 고른다. 권한 확인(ConcertPermissionChecker)과 같은 기준을 써서
// 화면에서 볼 수 없는 글·일정의 알림은 받지 않게 한다
@Component
@RequiredArgsConstructor
class NotificationRecipientFinder {

  private final ConcertTeamRepository concertTeamRepository;
  private final BandMemberRepository bandMemberRepository;
  private final ConcertPermissionChecker concertPermissionChecker;
  private final AccountOwnerReader accountOwnerReader;

  // 피드 글·일정을 볼 수 있는 사람: 공개 범위가 ALL이면 참여 팀 전체, TEAM이면 고른 밴드 중
  // 아직 참여 중인 팀의 현재 멤버
  Set<Long> audience(Long concertId, FeedVisibility visibility, Set<Long> bandIds) {
    Set<Long> joinedBandIds =
        concertTeamRepository.findLineup(concertId, ConcertTeamStatus.JOINED).stream()
            .map(ConcertTeam::getBandId)
            .collect(Collectors.toCollection(LinkedHashSet::new));
    if (visibility == FeedVisibility.TEAM) {
      joinedBandIds.retainAll(bandIds);
    }
    if (joinedBandIds.isEmpty()) {
      return Set.of();
    }
    return bandMemberRepository.findUserIdsByBandIdIn(
        joinedBandIds, BandMemberStatus.ACTIVE, BandStatus.ACTIVE);
  }

  // 밴드의 지금 멤버 전원 (밴드가 삭제됐으면 없음)
  Set<Long> bandMembers(Long bandId) {
    return bandMemberRepository.findUserIdsByBandIdIn(
        Set.of(bandId), BandMemberStatus.ACTIVE, BandStatus.ACTIVE);
  }

  // 밴드의 지금 대표자. 없으면 null
  Long bandLeader(Long bandId) {
    return accountOwnerReader.hostLeaderUserId(bandId);
  }

  // 이 사람이 지금 그 글을 볼 수 있는지 (글 상세 접근 검사와 같은 기준)
  boolean canSee(Long concertId, Long userId, FeedVisibility visibility, Set<Long> bandIds) {
    Set<Long> myBandIds = concertPermissionChecker.participantBandIds(concertId, userId);
    if (myBandIds.isEmpty()) {
      return false;
    }
    return visibility != FeedVisibility.TEAM || !Collections.disjoint(myBandIds, bandIds);
  }

  // 티켓 관리자: 주최 대표자와 지금 유효한 계좌 주인. 같은 사람이면 한 명.
  // 저장된 계좌 주인이 유효하지 않으면 계좌 주인은 주최 대표자이므로 주최 대표자만 남는다
  Set<Long> ticketManagers(TicketPage page, Long hostBandId) {
    Set<Long> managers = new LinkedHashSet<>();
    managers.add(accountOwnerReader.hostLeaderUserId(hostBandId));
    if (accountOwnerReader.isStoredOwnerValid(page)) {
      managers.add(page.getAccountOwnerUserId());
    }
    managers.remove(null);
    return managers;
  }
}
