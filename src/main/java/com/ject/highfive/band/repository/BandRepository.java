package com.ject.highfive.band.repository;

import com.ject.highfive.band.entity.Band;
import com.ject.highfive.band.entity.BandStatus;
import jakarta.persistence.LockModeType;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface BandRepository extends JpaRepository<Band, Long>, JpaSpecificationExecutor<Band> {

  boolean existsByInviteCode(String inviteCode);

  // 방 코드 합류: 삭제된 밴드의 코드는 찾지 않는다
  Optional<Band> findByInviteCodeAndStatus(String inviteCode, BandStatus status);

  List<Band> findAllByIdInAndStatus(Collection<Long> ids, BandStatus status);

  // 밴드 프로필: 삭제된 밴드는 없는 밴드로 본다
  Optional<Band> findByIdAndStatus(Long id, BandStatus status);

  // 프로필 수정: 같은 밴드를 동시에 고치면 차례대로 처리한다 (지우고 다시 저장하는 목록이 섞이지 않게)
  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @Query("select b from Band b where b.id = :id and b.status = :status")
  Optional<Band> findForUpdate(@Param("id") Long id, @Param("status") BandStatus status);
}
