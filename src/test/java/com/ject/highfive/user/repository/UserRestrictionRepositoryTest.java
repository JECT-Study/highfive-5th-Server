package com.ject.highfive.user.repository;

import static org.assertj.core.api.Assertions.assertThat;

import com.ject.highfive.support.MySqlRepositoryTest;
import com.ject.highfive.user.entity.User;
import com.ject.highfive.user.entity.UserRestriction;
import jakarta.persistence.EntityManager;
import java.time.LocalDateTime;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

@MySqlRepositoryTest
class UserRestrictionRepositoryTest {

  private static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 9, 12, 0, 0);

  @Autowired UserRepository userRepository;
  @Autowired UserRestrictionRepository userRestrictionRepository;
  @Autowired EntityManager entityManager;

  @Test
  @DisplayName("운영자 수동 SQL INSERT 시 created_at·updated_at 기본값이 채워지고 활성 제한이 조회된다")
  void manualSqlInsertUsesDefaultTimestampsAndIsActive() {
    User user = userRepository.saveAndFlush(User.signUp());
    entityManager
        .createNativeQuery(
            "insert into user_restrictions (user_id, reason, restricted_until)"
                + " values (:userId, :reason, :until)")
        .setParameter("userId", user.getId())
        .setParameter("reason", "욕설, 괴롭힘")
        .setParameter("until", NOW.plusDays(7))
        .executeUpdate();
    entityManager.clear();

    UserRestriction active =
        userRestrictionRepository.findTopActiveByUserId(user.getId(), NOW).orElseThrow();

    assertThat(active.getReason()).isEqualTo("욕설, 괴롭힘");
    assertThat(active.getRestrictedUntil()).isEqualTo(NOW.plusDays(7));
    assertThat(active.getLiftedAt()).isNull();
    assertThat(active.getCreatedAt()).isNotNull();
    assertThat(active.getUpdatedAt()).isNotNull();
  }

  @Test
  @DisplayName("활성 제한은 만료·해제 행을 제외하고 영구 제한 → 가장 늦은 종료 시각 순으로 선택한다")
  void activeRestrictionPrecedenceAndExpiration() {
    User user = userRepository.saveAndFlush(User.signUp());
    // 이미 만료된 제한 (now == restrictedUntil도 만료)
    userRestrictionRepository.save(
        UserRestriction.builder()
            .userId(user.getId())
            .reason("만료된 제한")
            .restrictedUntil(NOW)
            .build());
    // 운영자가 수동 해제한 영구 제한
    userRestrictionRepository.save(
        UserRestriction.builder()
            .userId(user.getId())
            .reason("해제된 제한")
            .restrictedUntil(null)
            .liftedAt(NOW.minusHours(1))
            .build());
    // 7일 제한과 30일 제한 중 30일 제한이 우선
    userRestrictionRepository.save(
        UserRestriction.builder()
            .userId(user.getId())
            .reason("7일 정지")
            .restrictedUntil(NOW.plusDays(7))
            .build());
    userRestrictionRepository.save(
        UserRestriction.builder()
            .userId(user.getId())
            .reason("30일 정지")
            .restrictedUntil(NOW.plusDays(30))
            .build());
    entityManager.flush();
    entityManager.clear();

    UserRestriction tempWinner =
        userRestrictionRepository.findTopActiveByUserId(user.getId(), NOW).orElseThrow();
    assertThat(tempWinner.getReason()).isEqualTo("30일 정지");

    // 영구 제한이 추가되면 기간 제한보다 우선한다
    userRestrictionRepository.saveAndFlush(
        UserRestriction.builder()
            .userId(user.getId())
            .reason("영구 정지")
            .restrictedUntil(null)
            .build());
    entityManager.clear();

    UserRestriction permanentWinner =
        userRestrictionRepository.findTopActiveByUserId(user.getId(), NOW).orElseThrow();
    assertThat(permanentWinner.getReason()).isEqualTo("영구 정지");
    assertThat(permanentWinner.getRestrictedUntil()).isNull();
  }

  @Test
  @DisplayName("여러 회원 중 현재 활성 제한이 있는 회원 ID만 일괄 조회한다")
  void findActiveRestrictedUserIdsFiltersInactive() {
    User activeTemp = userRepository.save(User.signUp());
    User activePermanent = userRepository.save(User.signUp());
    User expired = userRepository.save(User.signUp());
    User lifted = userRepository.save(User.signUp());
    final User normal = userRepository.save(User.signUp());

    userRestrictionRepository.save(
        UserRestriction.builder()
            .userId(activeTemp.getId())
            .reason("기간 정지")
            .restrictedUntil(NOW.plusDays(1))
            .build());
    userRestrictionRepository.save(
        UserRestriction.builder()
            .userId(activePermanent.getId())
            .reason("영구 정지")
            .restrictedUntil(null)
            .build());
    userRestrictionRepository.save(
        UserRestriction.builder()
            .userId(expired.getId())
            .reason("만료 정지")
            .restrictedUntil(NOW.minusSeconds(1))
            .build());
    userRestrictionRepository.save(
        UserRestriction.builder()
            .userId(lifted.getId())
            .reason("해제 정지")
            .restrictedUntil(NOW.plusDays(5))
            .liftedAt(NOW.minusMinutes(10))
            .build());
    entityManager.flush();
    entityManager.clear();

    List<Long> restrictedIds =
        userRestrictionRepository.findActiveRestrictedUserIds(
            List.of(
                activeTemp.getId(),
                activePermanent.getId(),
                expired.getId(),
                lifted.getId(),
                normal.getId()),
            NOW);

    assertThat(restrictedIds)
        .containsExactlyInAnyOrder(activeTemp.getId(), activePermanent.getId());
  }
}
