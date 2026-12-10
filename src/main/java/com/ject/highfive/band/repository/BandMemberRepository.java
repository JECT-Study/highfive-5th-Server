package com.ject.highfive.band.repository;

import com.ject.highfive.band.entity.BandMember;
import com.ject.highfive.band.entity.BandMemberStatus;
import com.ject.highfive.band.entity.BandRole;
import com.ject.highfive.band.entity.BandStatus;
import jakarta.persistence.LockModeType;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface BandMemberRepository extends JpaRepository<BandMember, Long> {

  // 살아 있는 밴드에 현재 소속(ACTIVE)인지. 내 정보의 hasBand와 nextStep(BAND_START/HOME)이 쓴다
  boolean existsByUserIdAndStatusAndBandStatus(
      Long userId, BandMemberStatus status, BandStatus bandStatus);

  // 나간 행(LEFT)도 찾는다: 다시 합류할 때 같은 행을 되돌리려고 (UNIQUE(band_id, user_id))
  Optional<BandMember> findByBandIdAndUserId(Long bandId, Long userId);

  // 방 코드 합류 전 확인 조회: 지금 소속(ACTIVE)인지 확인한다 (나간 회원은 다시 합류할 수 있어 제외)
  boolean existsByBandIdAndUserIdAndStatus(Long bandId, Long userId, BandMemberStatus status);

  // 방 코드 합류 전 확인 조회: 현재 대표자 닉네임을 한 번의 조인으로 읽는다
  @Query(
      "select bm from BandMember bm join fetch bm.user"
          + " where bm.band.id = :bandId and bm.role = :role and bm.status = :status")
  Optional<BandMember> findByBandIdAndRoleAndStatusWithUser(
      @Param("bandId") Long bandId,
      @Param("role") BandRole role,
      @Param("status") BandMemberStatus status);

  // 내 밴드 목록: 밴드를 한 번의 조인으로 함께 읽어 카드마다 다시 조회하지 않는다. 합류한 순서(같으면 행 순서).
  // @EntityGraph + 파생 쿼리는 조건용·fetch용으로 bands를 두 번 조인해서 join fetch로 쓴다
  @Query(
      "select bm from BandMember bm join fetch bm.band b"
          + " where bm.user.id = :userId and bm.status = :status and b.status = :bandStatus"
          + " order by bm.joinedAt asc, bm.id asc")
  List<BandMember> findMyBands(
      @Param("userId") Long userId,
      @Param("status") BandMemberStatus status,
      @Param("bandStatus") BandStatus bandStatus);

  // 밴드 프로필의 팀원 목록: 회원을 한 번의 조인으로 함께 읽는다. 합류한 순서(같으면 행 순서)
  @Query(
      "select bm from BandMember bm join fetch bm.user"
          + " where bm.band.id = :bandId and bm.status = :status"
          + " order by bm.joinedAt asc, bm.id asc")
  List<BandMember> findMembersWithUser(
      @Param("bandId") Long bandId, @Param("status") BandMemberStatus status);

  @Query(
      "select m.band.id from BandMember m"
          + " where m.user.id = :userId and m.status = :status and m.band.status = :bandStatus")
  Set<Long> findBandIdsByUserIdAndStatusAndBandStatus(
      @Param("userId") Long userId,
      @Param("status") BandMemberStatus status,
      @Param("bandStatus") BandStatus bandStatus);

  // 이 밴드의 현재 대표자인지. 나갔거나 삭제된 밴드, 팀원은 false (JECT-248)
  @Query(
      "select count(m) > 0 from BandMember m"
          + " where m.user.id = :userId and m.band.id = :bandId and m.role = :role"
          + " and m.status = :status and m.band.status = :bandStatus")
  boolean existsByUserIdAndBandIdAndRoleAndStatusAndBandStatus(
      @Param("userId") Long userId,
      @Param("bandId") Long bandId,
      @Param("role") BandRole role,
      @Param("status") BandMemberStatus status,
      @Param("bandStatus") BandStatus bandStatus);

  // 살아 있는 밴드에 현재 소속(ACTIVE)인지. 공고 상세의 canInquire가 주최 밴드 팀원을 가린다 (JECT-302)
  @Query(
      "select count(m) > 0 from BandMember m"
          + " where m.user.id = :userId and m.band.id = :bandId"
          + " and m.status = :status and m.band.status = :bandStatus")
  boolean existsByBandIdAndUserIdAndStatusAndBandStatus(
      @Param("bandId") Long bandId,
      @Param("userId") Long userId,
      @Param("status") BandMemberStatus status,
      @Param("bandStatus") BandStatus bandStatus);

  // 내가 현재 대표자인 살아 있는 밴드 id. 공고 목록의 isMine을 페이지당 한 번에 판정한다 (JECT-302)
  @Query(
      "select m.band.id from BandMember m"
          + " where m.user.id = :userId and m.band.id in :bandIds and m.role = :role"
          + " and m.status = :status and m.band.status = :bandStatus")
  Set<Long> findLeaderBandIds(
      @Param("userId") Long userId,
      @Param("bandIds") Collection<Long> bandIds,
      @Param("role") BandRole role,
      @Param("status") BandMemberStatus status,
      @Param("bandStatus") BandStatus bandStatus);

  // 채팅 입력·수락 권한 (JECT-82): 살아 있는 밴드의 현재(ACTIVE) 대표자인지
  boolean existsByBandIdAndUserIdAndRoleAndStatusAndBandStatus(
      Long bandId, Long userId, BandRole role, BandMemberStatus status, BandStatus bandStatus);

  // 회원 탈퇴: 내 소속 행에 쓰기 락을 건다. 밴드 행은 잠그지 않으므로(for update of 소속 행만)
  // 먼저 BandRepository.findMyBandsForUpdate로 밴드 행을 잠근 뒤 부른다
  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @Query(
      "select bm from BandMember bm join fetch bm.band b"
          + " where bm.user.id = :userId and bm.status = :status and b.status = :bandStatus"
          + " order by bm.joinedAt asc, bm.id asc")
  List<BandMember> findMyBandsForUpdate(
      @Param("userId") Long userId,
      @Param("status") BandMemberStatus status,
      @Param("bandStatus") BandStatus bandStatus);

  // 회원 탈퇴: 대표자 외에 남은 팀원이 있는지 보려고 센다
  long countByBandIdAndStatus(Long bandId, BandMemberStatus status);

  // 알림 받는 사람: 여러 밴드의 현재 멤버 id. 삭제된 밴드는 뺀다. 두 밴드에 속한 사람은 한 번만
  @Query(
      "select distinct m.user.id from BandMember m"
          + " where m.band.id in :bandIds and m.status = :status and m.band.status = :bandStatus")
  Set<Long> findUserIdsByBandIdIn(
      @Param("bandIds") Collection<Long> bandIds,
      @Param("status") BandMemberStatus status,
      @Param("bandStatus") BandStatus bandStatus);

  // 여러 밴드의 팀원 수를 한 번에 센다. 팀원이 없는 밴드는 결과에 없다
  @Query(
      "select m.band.id as bandId, count(m) as memberCount from BandMember m"
          + " where m.band.id in :bandIds and m.status = :status"
          + " group by m.band.id")
  List<ActiveMemberCount> countByBandIds(
      @Param("bandIds") Collection<Long> bandIds, @Param("status") BandMemberStatus status);

  // 회원 탈퇴: 탈퇴 회원의 밴드 소속 행(현재 소속·이전에 나간 행 모두)을 즉시 삭제한다
  @Modifying(flushAutomatically = true)
  @Query("delete from BandMember m where m.user.id = :userId")
  void deleteAllByUserId(@Param("userId") Long userId);

  // 채팅 새 메시지 푸시 (JECT-82): 여러 밴드의 지금 대표자 id. 삭제된 밴드는 뺀다. 두 밴드의 대표자는 한 번만
  @Query(
      "select distinct m.user.id from BandMember m"
          + " where m.band.id in :bandIds and m.role = :role"
          + " and m.status = :status and m.band.status = :bandStatus")
  Set<Long> findUserIdsByBandIdInAndRole(
      @Param("bandIds") Collection<Long> bandIds,
      @Param("role") BandRole role,
      @Param("status") BandMemberStatus status,
      @Param("bandStatus") BandStatus bandStatus);
}
