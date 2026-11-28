package com.ject.highfive.band.repository;

import com.ject.highfive.band.entity.BandPosition;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface BandPositionRepository extends JpaRepository<BandPosition, Long> {

  List<BandPosition> findAllByBandIdOrderByIdAsc(Long bandId);
}
