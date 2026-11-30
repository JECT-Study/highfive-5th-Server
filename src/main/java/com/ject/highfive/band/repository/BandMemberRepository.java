package com.ject.highfive.band.repository;

import com.ject.highfive.band.entity.BandMember;
import com.ject.highfive.band.entity.BandMemberStatus;
import com.ject.highfive.band.entity.BandStatus;
import java.util.Optional;
import java.util.Set;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface BandMemberRepository extends JpaRepository<BandMember, Long> {

  // 살아 있는 밴드에 현재 소속(ACTIVE)인지. 내 정보의 hasBand와 nextStep(BAND_START/HOME)이 쓴다
  boolean existsByUserIdAndStatusAndBandStatus(
      Long userId, BandMemberStatus status, BandStatus bandStatus);

  // 나간 행(LEFT)도 찾는다: 다시 합류할 때 같은 행을 되돌리려고 (UNIQUE(band_id, user_id))
  Optional<BandMember> findByBandIdAndUserId(Long bandId, Long userId);

  @Query(
      "select m.band.id from BandMember m"
          + " where m.user.id = :userId and m.status = :status and m.band.status = :bandStatus")
  Set<Long> findBandIdsByUserIdAndStatusAndBandStatus(
      @Param("userId") Long userId,
      @Param("status") BandMemberStatus status,
      @Param("bandStatus") BandStatus bandStatus);
}
