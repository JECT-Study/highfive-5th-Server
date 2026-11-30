package com.ject.highfive.band.repository;

import com.ject.highfive.band.entity.BandGenre;
import java.util.Collection;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface BandGenreRepository extends JpaRepository<BandGenre, Long> {

  List<BandGenre> findAllByBandIdOrderByIdAsc(Long bandId);

  List<BandGenre> findAllByBandIdInOrderByIdAsc(Collection<Long> bandIds);
}
