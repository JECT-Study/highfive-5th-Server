package com.ject.highfive.user.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.ject.highfive.band.dto.BandJoinRequest;
import com.ject.highfive.band.entity.Band;
import com.ject.highfive.band.entity.BandMember;
import com.ject.highfive.band.entity.BandMemberStatus;
import com.ject.highfive.band.entity.BandRole;
import com.ject.highfive.band.entity.BandStatus;
import com.ject.highfive.band.exception.BandErrorCode;
import com.ject.highfive.band.repository.BandMemberRepository;
import com.ject.highfive.band.repository.BandRepository;
import com.ject.highfive.band.service.BandJoinService;
import com.ject.highfive.band.service.BandTeamService;
import com.ject.highfive.global.exception.BusinessException;
import com.ject.highfive.notification.repository.NotificationRepository;
import com.ject.highfive.support.BandFixture;
import com.ject.highfive.support.MySqlIntegrationTest;
import com.ject.highfive.user.entity.User;
import com.ject.highfive.user.entity.UserStatus;
import com.ject.highfive.user.exception.UserErrorCode;
import com.ject.highfive.user.repository.UserRepository;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.support.TransactionTemplate;

// 실제 MySQL에서 탈퇴와 위임·합류를 겹쳐, 밴드 행 잠금으로 차례로 처리되는지 본다.
// 잠금이 없으면 탈퇴한 회원이 대표자로 덮어쓰이거나, 삭제된 밴드에 팀원이 생긴다
@MySqlIntegrationTest
class UserWithdrawalConcurrencyTest {

  private static final LocalDateTime JOINED_AT = LocalDateTime.of(2026, 1, 1, 0, 0);
  // 뒤 요청이 앞 트랜잭션의 잠금에 막혀 있는지 볼 때 기다리는 시간
  private static final long BLOCKED_CHECK_MILLIS = 500;

  @Autowired UserWithdrawalService userWithdrawalService;
  @Autowired BandTeamService bandTeamService;
  @Autowired BandJoinService bandJoinService;
  @Autowired UserRepository userRepository;
  @Autowired BandRepository bandRepository;
  @Autowired BandMemberRepository bandMemberRepository;
  @Autowired NotificationRepository notificationRepository;
  @Autowired TransactionTemplate transactionTemplate;

  private final List<User> users = new ArrayList<>();
  private final List<Band> bands = new ArrayList<>();

  // 같은 컨테이너를 쓰는 다른 테스트의 데이터는 남겨 두고 이 테스트가 만든 것만 지운다
  @AfterEach
  void cleanUp() {
    for (Band band : bands) {
      for (User user : users) {
        bandMemberRepository
            .findByBandIdAndUserId(band.getId(), user.getId())
            .ifPresent(bandMemberRepository::delete);
      }
    }
    bandRepository.deleteAll(bands);
    // 위임하면 새 대표자에게 알림이 쌓여 회원보다 먼저 지운다
    transactionTemplate.executeWithoutResult(
        status ->
            users.forEach(user -> notificationRepository.deleteAllByReceiverUserId(user.getId())));
    userRepository.deleteAll(users);
  }

  private User newUser() {
    User user = userRepository.saveAndFlush(User.signUp());
    users.add(user);
    return user;
  }

  private Band bandWith(User leader, User... members) {
    Band band = bandRepository.saveAndFlush(BandFixture.band());
    bands.add(band);
    bandMemberRepository.saveAndFlush(BandMember.leader(band, leader, JOINED_AT));
    for (User member : members) {
      bandMemberRepository.saveAndFlush(BandMember.member(band, member, JOINED_AT));
    }
    return band;
  }

  // 뒤 요청이 잠금에 막혀 아직 끝나지 않았는지
  private void assertStillBlocked(Future<?> future) {
    assertThatThrownBy(() -> future.get(BLOCKED_CHECK_MILLIS, TimeUnit.MILLISECONDS))
        .as("밴드 행 잠금을 기다리지 않고 끝났습니다.")
        .isInstanceOf(TimeoutException.class);
  }

  private static Throwable causeOf(Future<?> future) throws Exception {
    try {
      future.get(10, TimeUnit.SECONDS);
      return null;
    } catch (ExecutionException e) {
      return e.getCause();
    }
  }

  @Test
  @DisplayName("위임 중인 밴드의 팀원이 탈퇴하면 위임이 끝날 때까지 기다렸다가, 대표자가 된 것을 보고 USER_006으로 막힌다")
  void withdrawWaitsForDelegation() throws Exception {
    User leader = newUser();
    User member = newUser();
    Band band = bandWith(leader, member);
    CountDownLatch locked = new CountDownLatch(1);
    CountDownLatch release = new CountDownLatch(1);
    ExecutorService executor = Executors.newFixedThreadPool(2);
    try {
      // A: 위임처럼 밴드 행을 먼저 잠그고, 커밋 전에 멈춰 있다가 팀원에게 대표자를 넘긴다
      final Future<?> delegation =
          executor.submit(
              () ->
                  transactionTemplate.executeWithoutResult(
                      status -> {
                        bandRepository.findForUpdate(band.getId(), BandStatus.ACTIVE);
                        locked.countDown();
                        await(release);
                        bandTeamService.delegateLeader(
                            leader.getId(), band.getId(), member.getId());
                      }));
      assertThat(locked.await(10, TimeUnit.SECONDS)).isTrue();

      // B: 팀원이 탈퇴한다. 밴드 행 잠금에서 기다려야 한다
      Future<?> withdrawal = executor.submit(() -> userWithdrawalService.withdraw(member.getId()));
      assertStillBlocked(withdrawal);

      release.countDown();
      assertThat(causeOf(delegation)).isNull();
      assertThat(causeOf(withdrawal))
          .isInstanceOf(BusinessException.class)
          .extracting("errorCode")
          .isEqualTo(UserErrorCode.WITHDRAWAL_BLOCKED);
    } finally {
      release.countDown();
      shutDown(executor);
    }

    BandMember newLeader =
        bandMemberRepository.findByBandIdAndUserId(band.getId(), member.getId()).orElseThrow();
    assertThat(newLeader.getRole()).isEqualTo(BandRole.LEADER);
    assertThat(newLeader.getStatus()).isEqualTo(BandMemberStatus.ACTIVE);
    assertThat(userRepository.findById(member.getId()).orElseThrow().getStatus())
        .isNotEqualTo(UserStatus.WITHDRAWN);
  }

  @Test
  @DisplayName("혼자인 밴드가 탈퇴로 삭제되는 중에 방 코드로 합류하면 삭제가 끝날 때까지 기다렸다가 BAND_002를 받는다")
  void joinWaitsForBandDeletion() throws Exception {
    User leader = newUser();
    User joiner = newUser();
    Band band = bandWith(leader);
    CountDownLatch locked = new CountDownLatch(1);
    CountDownLatch release = new CountDownLatch(1);
    ExecutorService executor = Executors.newFixedThreadPool(2);
    try {
      // A: 탈퇴처럼 밴드 행을 잠그고, 커밋 전에 멈춰 있다가 밴드를 삭제한다
      final Future<?> deletion =
          executor.submit(
              () ->
                  transactionTemplate.executeWithoutResult(
                      status -> {
                        Band lockedBand =
                            bandRepository
                                .findForUpdate(band.getId(), BandStatus.ACTIVE)
                                .orElseThrow();
                        locked.countDown();
                        await(release);
                        lockedBand.delete(LocalDateTime.now());
                      }));
      assertThat(locked.await(10, TimeUnit.SECONDS)).isTrue();

      // B: 다른 회원이 방 코드로 합류한다. 밴드 행 잠금에서 기다려야 한다
      Future<?> join =
          executor.submit(
              () ->
                  bandJoinService.join(joiner.getId(), new BandJoinRequest(band.getInviteCode())));
      assertStillBlocked(join);

      release.countDown();
      assertThat(causeOf(deletion)).isNull();
      assertThat(causeOf(join))
          .isInstanceOf(BusinessException.class)
          .extracting("errorCode")
          .isEqualTo(BandErrorCode.INVITE_CODE_NOT_FOUND);
    } finally {
      release.countDown();
      shutDown(executor);
    }

    assertThat(bandMemberRepository.findByBandIdAndUserId(band.getId(), joiner.getId())).isEmpty();
  }

  private static void await(CountDownLatch latch) {
    try {
      if (!latch.await(10, TimeUnit.SECONDS)) {
        throw new IllegalStateException("테스트 대기 시간이 지났습니다.");
      }
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
      throw new IllegalStateException(e);
    }
  }

  // 실패 경로에서도 워커 트랜잭션이 끝난 뒤 @AfterEach 정리가 돌도록 기다린다
  private static void shutDown(ExecutorService executor) throws InterruptedException {
    executor.shutdownNow();
    assertThat(executor.awaitTermination(5, TimeUnit.SECONDS)).isTrue();
  }
}
