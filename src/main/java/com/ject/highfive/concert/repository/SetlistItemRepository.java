package com.ject.highfive.concert.repository;

import com.ject.highfive.concert.entity.SetlistItem;
import java.util.Collection;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface SetlistItemRepository extends JpaRepository<SetlistItem, Long> {

  // 라인업(1.4): 여러 팀의 곡을 한 번에 읽는다. 팀 순서, 그 안에서 곡 순서
  List<SetlistItem> findByConcertTeamIdInOrderByConcertTeamIdAscPlayOrderAsc(
      Collection<Long> concertTeamIds);
}
