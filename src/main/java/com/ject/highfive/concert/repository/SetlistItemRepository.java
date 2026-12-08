package com.ject.highfive.concert.repository;

import com.ject.highfive.concert.entity.SetlistItem;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface SetlistItemRepository extends JpaRepository<SetlistItem, Long> {

  // 라인업(1.4): 여러 팀의 곡을 한 번에 읽는다. 팀 순서, 그 안에서 곡 순서
  List<SetlistItem> findByConcertTeamIdInOrderByConcertTeamIdAscPlayOrderAsc(
      Collection<Long> concertTeamIds);

  // 셋리스트 조회(1.7): 한 팀의 곡을 순서대로
  List<SetlistItem> findByConcertTeamIdOrderByPlayOrderAsc(Long concertTeamId);

  // 통째 저장(1.8): 기존 곡을 한 번에 지운다. 같은 트랜잭션에서 지운 행이 영속성 컨텍스트에 남지 않게 비운다
  @Modifying(flushAutomatically = true, clearAutomatically = true)
  @Query("delete from SetlistItem s where s.concertTeamId = :teamId")
  void deleteAllByTeamId(@Param("teamId") Long teamId);

  // 종료 후 삭제(D19): performDate < today가 Concert.hasEnded(today)와 같은 기준이다
  @Modifying(flushAutomatically = true, clearAutomatically = true)
  @Query(
      "delete from SetlistItem s"
          + " where s.songType = com.ject.highfive.concert.entity.SetlistSongType.SEARCHED"
          + " and s.concertTeamId in (select t.id from ConcertTeam t"
          + " where t.concert.performDate < :today)")
  int deleteSearchedOfEndedConcerts(@Param("today") LocalDate today);
}
