package com.ject.highfive.band.repository;

import com.ject.highfive.band.entity.BandRegionDistrict;
import java.util.Collection;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface BandRegionDistrictRepository extends JpaRepository<BandRegionDistrict, Long> {

  List<BandRegionDistrict> findAllByBandIdOrderByIdAsc(Long bandId);

  List<BandRegionDistrict> findAllByBandIdInOrderByIdAsc(Collection<Long> bandIds);

  // 프로필 수정은 지우고 다시 저장한다. 바로 DELETE 문을 실행해야 같은 값(UNIQUE)으로 다시 저장할 수 있다
  @Modifying(flushAutomatically = true)
  @Query("delete from BandRegionDistrict d where d.band.id = :bandId")
  void deleteAllByBandId(@Param("bandId") Long bandId);
}
