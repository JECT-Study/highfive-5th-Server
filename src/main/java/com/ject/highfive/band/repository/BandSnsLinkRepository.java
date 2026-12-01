package com.ject.highfive.band.repository;

import com.ject.highfive.band.entity.BandSnsLink;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface BandSnsLinkRepository extends JpaRepository<BandSnsLink, Long> {

  List<BandSnsLink> findAllByBandIdOrderBySortOrderAsc(Long bandId);
}
