package com.ject.highfive.band.repository;

import com.ject.highfive.band.entity.BandMedia;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface BandMediaRepository extends JpaRepository<BandMedia, Long> {

  // 사진·영상을 한 번에 읽어 종류별로 나눈다 (종류 안에서는 표시 순서)
  List<BandMedia> findAllByBandIdOrderByMediaTypeAscSortOrderAsc(Long bandId);

  // 프로필 수정은 지우고 다시 저장한다. 바로 DELETE 문을 실행해야 같은 값(UNIQUE)으로 다시 저장할 수 있다
  // (deleteAll은 Hibernate가 INSERT 뒤에 DELETE를 내보내 UNIQUE에 걸린다)
  @Modifying(flushAutomatically = true)
  @Query("delete from BandMedia m where m.band.id = :bandId")
  void deleteAllByBandId(@Param("bandId") Long bandId);
}
