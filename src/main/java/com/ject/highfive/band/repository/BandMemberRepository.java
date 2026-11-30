package com.ject.highfive.band.repository;

import com.ject.highfive.band.entity.BandMember;
import com.ject.highfive.band.entity.BandMemberStatus;
import com.ject.highfive.band.entity.BandStatus;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

public interface BandMemberRepository extends JpaRepository<BandMember, Long> {

  // 살아 있는 밴드에 현재 소속(ACTIVE)인지. 내 정보의 hasBand와 nextStep(BAND_START/HOME)이 쓴다
  boolean existsByUserIdAndStatusAndBandStatus(
      Long userId, BandMemberStatus status, BandStatus bandStatus);

  // 나간 행(LEFT)도 찾는다: 다시 합류할 때 같은 행을 되돌리려고 (UNIQUE(band_id, user_id))
  Optional<BandMember> findByBandIdAndUserId(Long bandId, Long userId);

  // 내 밴드 목록: 밴드를 함께 읽어 카드마다 밴드를 다시 조회하지 않는다. 합류한 순서(같으면 행 순서)
  @EntityGraph(attributePaths = "band")
  List<BandMember> findAllByUserIdAndStatusAndBandStatusOrderByJoinedAtAscIdAsc(
      Long userId, BandMemberStatus status, BandStatus bandStatus);
}
