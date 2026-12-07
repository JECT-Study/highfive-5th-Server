package com.ject.highfive.band.repository;

import com.ject.highfive.band.entity.Band;
import com.ject.highfive.band.entity.BandMemberStatus;
import com.ject.highfive.band.entity.BandStatus;
import jakarta.persistence.LockModeType;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface BandRepository extends JpaRepository<Band, Long>, JpaSpecificationExecutor<Band> {

  boolean existsByInviteCode(String inviteCode);

  List<Band> findAllByIdInAndStatus(Collection<Long> ids, BandStatus status);

  // 밴드 프로필: 삭제된 밴드는 없는 밴드로 본다
  Optional<Band> findByIdAndStatus(Long id, BandStatus status);

  // 방 코드 합류 전 확인 조회: DB를 바꾸지 않으므로 락 없이 살아 있는 밴드만 찾는다
  Optional<Band> findByInviteCodeAndStatus(String inviteCode, BandStatus status);

  // 프로필 수정: 같은 밴드를 동시에 고치면 차례대로 처리한다 (지우고 다시 저장하는 목록이 섞이지 않게)
  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @Query("select b from Band b where b.id = :id and b.status = :status")
  Optional<Band> findForUpdate(@Param("id") Long id, @Param("status") BandStatus status);

  // 방 코드 합류: 밴드 행을 잠가 혼자인 대표자의 탈퇴(밴드 삭제)와 차례로 처리한다.
  // 잠근 뒤 최신 값으로 다시 보므로, 먼저 삭제된 밴드는 찾지 못한다
  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @Query("select b from Band b where b.inviteCode = :inviteCode and b.status = :status")
  Optional<Band> findForUpdateByInviteCode(
      @Param("inviteCode") String inviteCode, @Param("status") BandStatus status);

  // 회원 탈퇴: 내가 지금 속한 살아 있는 밴드 행을 id 순으로 잠근다. 위임·내보내기·프로필 수정·합류도
  // 밴드 행을 먼저 잠그므로 차례로 처리되고, 여러 밴드를 잠글 때 순서가 같아 서로 기다리다 멈추지 않는다
  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @Query(
      "select b from Band b where b.status = :status and b.id in"
          + " (select m.band.id from BandMember m"
          + " where m.user.id = :userId and m.status = :memberStatus)"
          + " order by b.id asc")
  List<Band> findMyBandsForUpdate(
      @Param("userId") Long userId,
      @Param("memberStatus") BandMemberStatus memberStatus,
      @Param("status") BandStatus status);
}
