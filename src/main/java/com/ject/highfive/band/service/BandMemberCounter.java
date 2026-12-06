package com.ject.highfive.band.service;

import com.ject.highfive.band.entity.BandMemberStatus;
import com.ject.highfive.band.repository.ActiveMemberCount;
import com.ject.highfive.band.repository.BandMemberRepository;
import java.util.Collection;
import java.util.Map;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

// 밴드 카드에 보여 줄 팀원 수(지금 합류한 ACTIVE 인원). 목록 화면도 밴드 id 목록으로 한 번만 센다
@Component
@RequiredArgsConstructor
public class BandMemberCounter {

  private final BandMemberRepository bandMemberRepository;

  // 결과에 없는 밴드는 팀원이 0명이다
  @Transactional(readOnly = true)
  public Map<Long, Integer> countActiveMembers(Collection<Long> bandIds) {
    if (bandIds == null || bandIds.isEmpty()) {
      return Map.of();
    }
    return bandMemberRepository.countByBandIds(bandIds, BandMemberStatus.ACTIVE).stream()
        .collect(
            Collectors.toMap(
                ActiveMemberCount::getBandId, count -> count.getMemberCount().intValue()));
  }
}
