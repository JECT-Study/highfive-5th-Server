package com.ject.highfive.band.repository;

import com.ject.highfive.band.entity.BandMember;
import com.ject.highfive.band.entity.BandMemberStatus;
import com.ject.highfive.band.entity.BandStatus;
import org.springframework.data.jpa.repository.JpaRepository;

public interface BandMemberRepository extends JpaRepository<BandMember, Long> {

  // 살아 있는 밴드에 현재 소속(ACTIVE)인지. 내 정보의 hasBand와 nextStep(BAND_START/HOME)이 쓴다
  boolean existsByUserIdAndStatusAndBandStatus(
      Long userId, BandMemberStatus status, BandStatus bandStatus);
}
