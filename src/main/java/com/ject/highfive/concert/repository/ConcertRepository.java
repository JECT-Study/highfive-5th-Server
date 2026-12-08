package com.ject.highfive.concert.repository;

import com.ject.highfive.concert.entity.Concert;
import com.ject.highfive.concert.entity.ConcertTeamStatus;
import jakarta.persistence.LockModeType;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ConcertRepository extends JpaRepository<Concert, Long> {

  // 수정·공고 작성이 같은 공연을 동시에 다루면 차례로 처리한다 (의사결정 D12).
  // 같은 version으로 거의 동시에 온 두 수정 중 뒤 요청은 앞 요청이 커밋한 뒤 버전 비교에서 409가 된다
  @Lock(LockModeType.PESSIMISTIC_WRITE)
  Optional<Concert> findByIdAndDeletedAtIsNull(Long id);

  // 합동공연 페이지 조회(JECT-227)용. 위 메서드의 락은 수정끼리 차례로 처리하려는 것이라 읽기는 줄을 세우지 않는다.
  // findWithoutLock…의 WithoutLock은 Spring Data가 무시하는 부분으로, 락 걸린 메서드와 이름으로 구분한다
  Optional<Concert> findWithoutLockByIdAndDeletedAtIsNull(Long id);

  // 회원 탈퇴: 삭제될 밴드가 주최한 공연 (환불 대기 확인용)
  List<Concert> findAllByHostBandIdInAndDeletedAtIsNullOrderByIdAsc(Collection<Long> hostBandIds);

  // 내 공연: 내 밴드 중 하나라도 참여(주최 포함) 중인 살아 있는 공연. 두 팀으로 참여해도 한 번만 나오도록 exists.
  // 진행 중: 공연 날짜가 오늘 이후이거나 미정. 가까운 날짜 순, 미정은 맨 뒤
  @Query(
      value =
          "select c from Concert c where c.deletedAt is null"
              + " and exists (select t.id from ConcertTeam t where t.concert = c"
              + " and t.status = :teamStatus and t.bandId in :bandIds)"
              + " and (c.performDate is null or c.performDate >= :today)"
              + " order by c.performDate asc nulls last, c.id asc",
      countQuery =
          "select count(c) from Concert c where c.deletedAt is null"
              + " and exists (select t.id from ConcertTeam t where t.concert = c"
              + " and t.status = :teamStatus and t.bandId in :bandIds)"
              + " and (c.performDate is null or c.performDate >= :today)")
  Page<Concert> findMyOngoing(
      @Param("bandIds") Collection<Long> bandIds,
      @Param("teamStatus") ConcertTeamStatus teamStatus,
      @Param("today") LocalDate today,
      Pageable pageable);

  // 밴드 프로필의 우리 밴드 공연: 이 밴드가 참여(주최 포함) 중인 끝나지 않은 공연.
  // 내 공연의 진행 중 목록과 같은 정렬(가까운 날짜 순, 미정은 맨 뒤, 같은 날짜는 id 순)
  @Query(
      "select c from Concert c where c.deletedAt is null"
          + " and exists (select t.id from ConcertTeam t where t.concert = c"
          + " and t.status = :teamStatus and t.bandId = :bandId)"
          + " and (c.performDate is null or c.performDate >= :today)"
          + " order by c.performDate asc nulls last, c.id asc")
  List<Concert> findOngoingByBandId(
      @Param("bandId") Long bandId,
      @Param("teamStatus") ConcertTeamStatus teamStatus,
      @Param("today") LocalDate today);

  // 지난 공연: 공연 날짜가 오늘 전(다음 날 0시부터 지난 공연). 최근 공연 순
  @Query(
      value =
          "select c from Concert c where c.deletedAt is null"
              + " and exists (select t.id from ConcertTeam t where t.concert = c"
              + " and t.status = :teamStatus and t.bandId in :bandIds)"
              + " and c.performDate < :today"
              + " order by c.performDate desc, c.id desc",
      countQuery =
          "select count(c) from Concert c where c.deletedAt is null"
              + " and exists (select t.id from ConcertTeam t where t.concert = c"
              + " and t.status = :teamStatus and t.bandId in :bandIds)"
              + " and c.performDate < :today")
  Page<Concert> findMyPast(
      @Param("bandIds") Collection<Long> bandIds,
      @Param("teamStatus") ConcertTeamStatus teamStatus,
      @Param("today") LocalDate today,
      Pageable pageable);
}
