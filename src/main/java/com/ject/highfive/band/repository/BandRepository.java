package com.ject.highfive.band.repository;

import com.ject.highfive.band.entity.Band;
import com.ject.highfive.band.entity.BandStatus;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface BandRepository extends JpaRepository<Band, Long> {

  boolean existsByInviteCode(String inviteCode);

  // 방 코드 합류: 삭제된 밴드의 코드는 찾지 않는다
  Optional<Band> findByInviteCodeAndStatus(String inviteCode, BandStatus status);
}
