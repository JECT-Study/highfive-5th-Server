package com.ject.highfive.user.service;

import com.ject.highfive.band.entity.BandMemberStatus;
import com.ject.highfive.band.entity.BandStatus;
import com.ject.highfive.band.repository.BandMemberRepository;
import com.ject.highfive.user.entity.User;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

// 살아 있는 밴드에 ACTIVE로 속해 있는지. 내 정보 조회의 hasBand와 nextStep(BAND_START/HOME)이 쓴다
@Component
@RequiredArgsConstructor
public class ActiveBandChecker {

  private final BandMemberRepository bandMemberRepository;

  public boolean hasActiveBand(User user) {
    return bandMemberRepository.existsByUserIdAndStatusAndBandStatus(
        user.getId(), BandMemberStatus.ACTIVE, BandStatus.ACTIVE);
  }
}
