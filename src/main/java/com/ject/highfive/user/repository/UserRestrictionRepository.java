package com.ject.highfive.user.repository;

import com.ject.highfive.user.entity.UserRestriction;
import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface UserRestrictionRepository extends JpaRepository<UserRestriction, Long> {

  // 해제되지 않고 기간이 남아 있는 제한 중 영구 제한 우선, 종료 시각이 가장 늦은 행을 우선 반환한다
  @Query(
      "select r from UserRestriction r "
          + "where r.userId = :userId "
          + "and r.liftedAt is null "
          + "and (r.restrictedUntil is null or r.restrictedUntil > :now) "
          + "order by case when r.restrictedUntil is null then 0 else 1 end asc, "
          + "r.restrictedUntil desc, r.id desc")
  List<UserRestriction> findActiveByUserId(
      @Param("userId") Long userId, @Param("now") LocalDateTime now, Pageable pageable);

  default Optional<UserRestriction> findTopActiveByUserId(Long userId, LocalDateTime now) {
    return findActiveByUserId(userId, now, PageRequest.of(0, 1)).stream().findFirst();
  }

  // 푸시 발송 대상자 중 현재 이용 제한 중인 회원 ID만 한 번에 조회한다
  @Query(
      "select distinct r.userId from UserRestriction r "
          + "where r.userId in :userIds "
          + "and r.liftedAt is null "
          + "and (r.restrictedUntil is null or r.restrictedUntil > :now)")
  List<Long> findActiveRestrictedUserIds(
      @Param("userIds") Collection<Long> userIds, @Param("now") LocalDateTime now);
}
