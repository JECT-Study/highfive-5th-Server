package com.ject.highfive.ticket.service;

import com.ject.highfive.band.entity.Band;
import com.ject.highfive.band.entity.BandMember;
import com.ject.highfive.band.entity.BandMemberStatus;
import com.ject.highfive.band.entity.BandRole;
import com.ject.highfive.band.entity.BandStatus;
import com.ject.highfive.band.repository.BandMemberRepository;
import com.ject.highfive.band.repository.BandRepository;
import com.ject.highfive.concert.entity.ConcertTeam;
import com.ject.highfive.concert.entity.ConcertTeamStatus;
import com.ject.highfive.concert.repository.ConcertTeamRepository;
import com.ject.highfive.concert.service.ConcertPermissionChecker;
import com.ject.highfive.ticket.dto.AccountOwnerCandidatesResponse;
import com.ject.highfive.ticket.dto.AccountOwnerResponse;
import com.ject.highfive.ticket.entity.TicketPage;
import com.ject.highfive.user.entity.User;
import com.ject.highfive.user.entity.UserPosition;
import com.ject.highfive.user.repository.UserPositionRepository;
import com.ject.highfive.user.repository.UserRepository;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

// 계좌 주인(#44)을 읽는다. 저장된 계좌 주인이 지금 참여 팀 멤버가 아니면 주최 대표자로 본다.
// 참여 팀 멤버 판단은 공연 권한(ConcertPermissionChecker)과 같은 기준을 쓴다.
// 내보내기·나가기·탈퇴·팀이 공연에서 빠짐 중 무엇이든 같은 결과가 나오도록 이벤트 대신 읽을 때 판단한다
@Component
@RequiredArgsConstructor
public class AccountOwnerReader {

  private final BandMemberRepository bandMemberRepository;
  private final BandRepository bandRepository;
  private final ConcertTeamRepository concertTeamRepository;
  private final ConcertPermissionChecker concertPermissionChecker;
  private final UserRepository userRepository;
  private final UserPositionRepository userPositionRepository;

  // 지금 유효한 계좌 주인. 주최 밴드에 대표자가 없으면 null
  public Long resolveOwnerUserId(TicketPage page, Long hostBandId) {
    if (isStoredOwnerValid(page)) {
      return page.getAccountOwnerUserId();
    }
    return hostLeaderUserId(hostBandId);
  }

  // 저장된 계좌 주인이 지금도 참여 팀 멤버인지. 아니면 주최 대표자가 계좌 주인이다
  public boolean isStoredOwnerValid(TicketPage page) {
    return !concertPermissionChecker
        .participantBandIds(page.getConcertId(), page.getAccountOwnerUserId())
        .isEmpty();
  }

  // 상단 바: 이름과 소속 밴드 (#44). 계좌 주인이 없으면 null
  public AccountOwnerResponse summary(Long concertId, Long ownerUserId) {
    if (ownerUserId == null) {
      return null;
    }
    String nickname = userRepository.findById(ownerUserId).map(User::getNickname).orElse(null);
    List<String> bandNames =
        bandRepository
            .findAllByIdInAndStatus(
                concertPermissionChecker.participantBandIds(concertId, ownerUserId),
                BandStatus.ACTIVE)
            .stream()
            .map(Band::getName)
            .toList();
    return new AccountOwnerResponse(ownerUserId, nickname, bandNames);
  }

  // 변경 시트: 참여 밴드마다 팀원 목록 (#44).
  // 팀 수만큼 팀원 조회를 한다. 참여 팀은 몇 개뿐이라 지금은 그대로 두고, 필요하면 한 번에 읽도록 바꾼다
  public AccountOwnerCandidatesResponse candidates(Long concertId, Long currentOwnerUserId) {
    List<ConcertTeam> teams = concertTeamRepository.findLineup(concertId, ConcertTeamStatus.JOINED);
    Map<Long, Band> bands =
        bandRepository
            .findAllByIdInAndStatus(
                teams.stream().map(ConcertTeam::getBandId).toList(), BandStatus.ACTIVE)
            .stream()
            .collect(Collectors.toMap(Band::getId, Function.identity()));

    // 공연 순서대로, 삭제된 밴드는 뺀다
    Map<Band, List<BandMember>> membersByBand = new LinkedHashMap<>();
    teams.stream()
        .map(team -> bands.get(team.getBandId()))
        .filter(Objects::nonNull)
        .forEach(
            band ->
                membersByBand.put(
                    band,
                    bandMemberRepository.findMembersWithUser(
                        band.getId(), BandMemberStatus.ACTIVE)));

    // 두 팀에 속한 사람을 표시하려고 사람마다 참여 밴드 이름을 모은다
    Map<Long, List<String>> bandNamesByUser = new LinkedHashMap<>();
    membersByBand.forEach(
        (band, members) ->
            members.forEach(
                member ->
                    bandNamesByUser
                        .computeIfAbsent(member.getUser().getId(), id -> new ArrayList<>())
                        .add(band.getName())));
    Map<Long, List<UserPosition>> positionsByUser =
        userPositionRepository.findAllByUserIdInOrderByIdAsc(bandNamesByUser.keySet()).stream()
            .collect(Collectors.groupingBy(position -> position.getUser().getId()));

    List<AccountOwnerCandidatesResponse.BandEntry> entries =
        membersByBand.entrySet().stream()
            .map(
                entry ->
                    new AccountOwnerCandidatesResponse.BandEntry(
                        entry.getKey().getId(),
                        entry.getKey().getName(),
                        entry.getValue().size(),
                        entry.getValue().stream()
                            .sorted(
                                Comparator.comparing(member -> member.getRole() != BandRole.LEADER))
                            .map(
                                member ->
                                    toMember(
                                        member,
                                        entry.getKey().getName(),
                                        positionsByUser,
                                        bandNamesByUser,
                                        currentOwnerUserId))
                            .toList()))
            .toList();
    return new AccountOwnerCandidatesResponse(currentOwnerUserId, entries);
  }

  private AccountOwnerCandidatesResponse.Member toMember(
      BandMember member,
      String bandName,
      Map<Long, List<UserPosition>> positionsByUser,
      Map<Long, List<String>> bandNamesByUser,
      Long currentOwnerUserId) {
    User user = member.getUser();
    List<UserPosition> positions = positionsByUser.getOrDefault(user.getId(), List.of());
    return new AccountOwnerCandidatesResponse.Member(
        user.getId(),
        user.getNickname(),
        user.getProfileImageUrl(),
        member.getRole(),
        positions.stream().map(position -> position.getPositionCode().name()).toList(),
        positions.stream()
            .map(UserPosition::getCustomName)
            .filter(Objects::nonNull)
            .findFirst()
            .orElse(null),
        user.getId().equals(currentOwnerUserId),
        bandNamesByUser.get(user.getId()).stream().filter(name -> !name.equals(bandName)).toList());
  }

  // 주최 대표자. 대표자가 없으면 null (알림 받는 사람에도 쓴다)
  public Long hostLeaderUserId(Long hostBandId) {
    return bandMemberRepository.findMembersWithUser(hostBandId, BandMemberStatus.ACTIVE).stream()
        .filter(BandMember::isActiveLeader)
        .map(member -> member.getUser().getId())
        .findFirst()
        .orElse(null);
  }
}
