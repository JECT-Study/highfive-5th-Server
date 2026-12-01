package com.ject.highfive.band.repository;

import com.ject.highfive.band.entity.BandMedia;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface BandMediaRepository extends JpaRepository<BandMedia, Long> {

  // 사진·영상을 한 번에 읽어 종류별로 나눈다 (종류 안에서는 표시 순서)
  List<BandMedia> findAllByBandIdOrderByMediaTypeAscSortOrderAsc(Long bandId);
}
