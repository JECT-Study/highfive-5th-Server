package com.ject.highfive.band.repository;

import com.ject.highfive.band.entity.Band;
import com.ject.highfive.band.entity.BandStatus;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

public interface BandRepository extends JpaRepository<Band, Long>, JpaSpecificationExecutor<Band> {

  boolean existsByInviteCode(String inviteCode);

  // 방 코드 합류: 삭제된 밴드의 코드는 찾지 않는다
  Optional<Band> findByInviteCodeAndStatus(String inviteCode, BandStatus status);

  List<Band> findAllByIdInAndStatus(Collection<Long> ids, BandStatus status);

  // 밴드 프로필: 삭제된 밴드는 없는 밴드로 본다
  Optional<Band> findByIdAndStatus(Long id, BandStatus status);
}
