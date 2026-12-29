package com.ject.highfive.chat.service;

import com.ject.highfive.band.entity.Band;
import com.ject.highfive.band.entity.BandMemberStatus;
import com.ject.highfive.band.entity.BandRole;
import com.ject.highfive.band.entity.BandStatus;
import com.ject.highfive.band.repository.BandMemberRepository;
import com.ject.highfive.band.repository.BandRepository;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

// 실제 밴드 소속으로 채팅 권한을 판단한다 (JECT-82, 임시 밴드 DummyChatBandReader를 대신함).
// 권한을 저장하지 않고 요청마다 조회하므로, 대표자 위임·탈퇴·밴드 삭제가 따로 처리하지 않아도 바로 반영된다
@Component
@RequiredArgsConstructor
public class BandMemberChatBandReader implements ChatBandReader {

  private final BandMemberRepository bandMemberRepository;
  private final BandRepository bandRepository;

  // 살아 있는 밴드에 현재 소속(ACTIVE)인 밴드
  @Override
  public Set<Long> findBandIds(Long userId) {
    return bandMemberRepository.findBandIdsByUserIdAndStatusAndBandStatus(
        userId, BandMemberStatus.ACTIVE, BandStatus.ACTIVE);
  }

  @Override
  public boolean isLeader(Long userId, Long bandId) {
    return bandMemberRepository.existsByBandIdAndUserIdAndRoleAndStatusAndBandStatus(
        bandId, userId, BandRole.LEADER, BandMemberStatus.ACTIVE, BandStatus.ACTIVE);
  }

  // 삭제된 밴드도 이름·사진은 보여 준다. 대화 상대가 누구였는지는 남아야 한다
  @Override
  public Map<Long, ChatBandSummary> findSummaries(Collection<Long> bandIds) {
    if (bandIds.isEmpty()) {
      return Map.of();
    }
    return bandRepository.findAllById(bandIds).stream()
        .collect(Collectors.toMap(Band::getId, BandMemberChatBandReader::toSummary));
  }

  private static ChatBandSummary toSummary(Band band) {
    return new ChatBandSummary(band.getId(), band.getName(), band.getProfileImageUrl());
  }

  @Override
  public boolean isActiveBand(Long bandId) {
    return !bandRepository.findAllByIdInAndStatus(List.of(bandId), BandStatus.ACTIVE).isEmpty();
  }

  // 빈 IN ()은 쿼리 오류라 미리 돌려준다
  @Override
  public Set<Long> findActiveBandIds(Collection<Long> bandIds) {
    if (bandIds.isEmpty()) {
      return Set.of();
    }
    return bandRepository.findAllByIdInAndStatus(bandIds, BandStatus.ACTIVE).stream()
        .map(Band::getId)
        .collect(Collectors.toSet());
  }

  // 빈 IN ()은 쿼리 오류라 미리 돌려준다
  @Override
  public Set<Long> findLeaderUserIds(Collection<Long> bandIds) {
    if (bandIds.isEmpty()) {
      return Set.of();
    }
    return bandMemberRepository.findUserIdsByBandIdInAndRole(
        bandIds, BandRole.LEADER, BandMemberStatus.ACTIVE, BandStatus.ACTIVE);
  }

  // 빈 IN ()은 쿼리 오류라 미리 돌려준다
  @Override
  public Set<Long> findMemberUserIds(Collection<Long> bandIds) {
    if (bandIds.isEmpty()) {
      return Set.of();
    }
    return bandMemberRepository.findUserIdsByBandIdIn(
        bandIds, BandMemberStatus.ACTIVE, BandStatus.ACTIVE);
  }

  // 빈 IN ()은 쿼리 오류라 미리 돌려준다
  @Override
  public Set<Long> findLeaderBandIds(Long userId, Collection<Long> bandIds) {
    if (bandIds.isEmpty()) {
      return Set.of();
    }
    return bandMemberRepository.findLeaderBandIds(
        userId, bandIds, BandRole.LEADER, BandMemberStatus.ACTIVE, BandStatus.ACTIVE);
  }
}
