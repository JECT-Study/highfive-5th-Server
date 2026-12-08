package com.ject.highfive.concert.repository;

import com.ject.highfive.concert.entity.ConcertTeam;
import com.ject.highfive.concert.entity.ConcertTeamStatus;
import jakarta.persistence.LockModeType;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ConcertTeamRepository extends JpaRepository<ConcertTeam, Long> {

  long countByConcertIdAndStatusAndBandIdNot(Long concertId, ConcertTeamStatus status, Long bandId);

  // 참여 팀 멤버 확인(JECT-226·227). 사용자가 속한 밴드 중 이 공연의 해당 상태 팀
  List<ConcertTeam> findByConcertIdAndStatusAndBandIdIn(
      Long concertId, ConcertTeamStatus status, Collection<Long> bandIds);

  // 공고 목록(2.5)의 합류 팀 수. 주최 팀은 빼고 센다(recruitTeamCount와 같은 기준). 팀이 없는 공연은 결과에 없다
  @Query(
      "select t.concert.id as concertId, count(t) as joinedTeamCount from ConcertTeam t"
          + " where t.concert.id in :concertIds and t.status = :status"
          + " and t.bandId <> t.concert.hostBandId"
          + " group by t.concert.id")
  List<JoinedTeamCount> countGuestTeamsByConcertIds(
      @Param("concertIds") Collection<Long> concertIds, @Param("status") ConcertTeamStatus status);

  // 밴드 공연 목록의 참여 팀 수(주최 팀 포함). 한 번의 집계 쿼리로 읽는다
  @Query(
      "select t.concert.id as concertId, count(t) as joinedTeamCount from ConcertTeam t"
          + " where t.concert.id in :concertIds and t.status = :status"
          + " group by t.concert.id")
  List<JoinedTeamCount> countTeamsByConcertIds(
      @Param("concertIds") Collection<Long> concertIds, @Param("status") ConcertTeamStatus status);

  // 공고 상세(2.7)·라인업(1.4)의 팀 순서. MySQL은 오름차순에서 NULL을 앞에 두므로 nulls last를 쓴다.
  // 메서드 이름 방식(OrderByLineupOrderAsc)은 NULL이 앞에 와서 쓰지 않는다. Hibernate가 MySQL에 맞게 바꿔 보낸다
  @Query(
      "select t from ConcertTeam t where t.concert.id = :concertId and t.status = :status"
          + " order by t.lineupOrder asc nulls last, t.id asc")
  List<ConcertTeam> findLineup(
      @Param("concertId") Long concertId, @Param("status") ConcertTeamStatus status);

  // 문의 수락(JECT-82). (concert_id, band_id)가 UNIQUE라 나간·내보낸 팀도 이 행으로 다시 합류한다
  Optional<ConcertTeam> findByConcertIdAndBandId(Long concertId, Long bandId);

  // 회원 탈퇴: 삭제될 밴드가 참여 중인(주최 포함) 공연을 함께 읽는다. 삭제된 공연은 뺀다
  @Query(
      "select t from ConcertTeam t join fetch t.concert c"
          + " where t.bandId in :bandIds and t.status = :status and c.deletedAt is null"
          + " order by c.id asc")
  List<ConcertTeam> findWithConcertByBandIdIn(
      @Param("bandIds") Collection<Long> bandIds, @Param("status") ConcertTeamStatus status);

  // 내 공연: 페이지의 공연들에 참여 중인 내 팀(두 팀으로 참여하면 둘 다)
  List<ConcertTeam> findByConcertIdInAndStatusAndBandIdIn(
      Collection<Long> concertIds, ConcertTeamStatus status, Collection<Long> bandIds);

  // 셋리스트 조회(JECT-234): 지금 참여 중인 팀만
  Optional<ConcertTeam> findByConcertIdAndBandIdAndStatus(
      Long concertId, Long bandId, ConcertTeamStatus status);

  // 셋리스트 저장(JECT-234): 같은 팀의 동시 저장을 차례로 처리한다. 다른 팀은 막지 않는다
  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @Query(
      "select t from ConcertTeam t where t.concert.id = :concertId and t.bandId = :bandId"
          + " and t.status = com.ject.highfive.concert.entity.ConcertTeamStatus.JOINED")
  Optional<ConcertTeam> findForUpdateJoined(
      @Param("concertId") Long concertId, @Param("bandId") Long bandId);
}
