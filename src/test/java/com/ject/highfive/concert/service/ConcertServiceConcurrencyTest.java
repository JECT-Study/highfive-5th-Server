package com.ject.highfive.concert.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.ject.highfive.band.entity.Band;
import com.ject.highfive.band.entity.BandMember;
import com.ject.highfive.band.repository.BandMemberRepository;
import com.ject.highfive.band.repository.BandRepository;
import com.ject.highfive.concert.dto.ConcertUpdateRequest;
import com.ject.highfive.concert.dto.LineupReorderRequest;
import com.ject.highfive.concert.entity.Concert;
import com.ject.highfive.concert.entity.ConcertTeam;
import com.ject.highfive.concert.entity.ConcertTeamStatus;
import com.ject.highfive.concert.entity.Genre;
import com.ject.highfive.concert.exception.ConcertErrorCode;
import com.ject.highfive.concert.repository.ConcertRepository;
import com.ject.highfive.concert.repository.ConcertTeamRepository;
import com.ject.highfive.global.exception.BusinessException;
import com.ject.highfive.recruit.entity.RecruitPost;
import com.ject.highfive.recruit.repository.RecruitPostRepository;
import com.ject.highfive.support.BandFixture;
import com.ject.highfive.support.ConcertFixture;
import com.ject.highfive.support.MySqlIntegrationTest;
import com.ject.highfive.support.RecruitPostFixture;
import com.ject.highfive.user.entity.User;
import com.ject.highfive.user.repository.UserRepository;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.support.TransactionTemplate;

// 실제 MySQL에서 두 트랜잭션을 겹쳐 비관적 락과 버전 비교가 함께 동작하는지 본다 (의사결정 D12)
@MySqlIntegrationTest
class ConcertServiceConcurrencyTest {

  private static final LocalDate PERFORM_DATE = LocalDate.of(2999, 12, 20);

  @Autowired ConcertService concertService;
  @Autowired ConcertRepository concertRepository;
  @Autowired ConcertTeamRepository concertTeamRepository;
  @Autowired RecruitPostRepository recruitPostRepository;
  @Autowired TransactionTemplate transactionTemplate;

  @Autowired UserRepository userRepository;
  @Autowired BandRepository bandRepository;
  @Autowired BandMemberRepository bandMemberRepository;

  private User user;
  private Band band;
  private BandMember member;
  private Band guestBand;

  // 같은 컨테이너를 쓰는 다른 테스트의 회원·밴드는 남겨 두고 이 테스트가 만든 것만 지운다
  @AfterEach
  void cleanUp() {
    recruitPostRepository.deleteAll();
    concertTeamRepository.deleteAll();
    concertRepository.deleteAll();
    if (member != null) {
      bandMemberRepository.delete(member);
    }
    if (band != null) {
      bandRepository.delete(band);
    }
    if (guestBand != null) {
      bandRepository.delete(guestBand);
    }
    if (user != null) {
      userRepository.delete(user);
    }
  }

  private ConcertUpdateRequest request(String title, Long version) {
    return request(title, PERFORM_DATE, version);
  }

  private ConcertUpdateRequest request(String title, LocalDate performDate, Long version) {
    return new ConcertUpdateRequest(
        title,
        List.of(Genre.ROCK),
        null,
        3,
        performDate,
        null,
        null,
        null,
        null,
        null,
        null,
        null,
        null,
        null,
        version);
  }

  @Test
  @DisplayName("같은 버전으로 동시에 수정하면 뒤 요청은 앞 요청이 끝날 때까지 기다렸다가 CONCERT_012를 받는다")
  void concurrentSameVersionUpdateWaitsThenRejected() throws Exception {
    // 요청자가 주최 밴드의 멤버라 참여 팀 멤버 확인을 통과한다
    user = userRepository.saveAndFlush(User.signUp());
    band = bandRepository.saveAndFlush(BandFixture.band());
    member = bandMemberRepository.saveAndFlush(BandMember.leader(band, user, LocalDateTime.now()));
    Concert saved = concertRepository.saveAndFlush(ConcertFixture.concert(band.getId()));
    concertTeamRepository.saveAndFlush(
        ConcertTeam.builder().concert(saved).bandId(band.getId()).build());
    final Long userId = user.getId();
    Long concertId = saved.getId();
    CountDownLatch firstLocked = new CountDownLatch(1);
    CountDownLatch releaseFirst = new CountDownLatch(1);
    ExecutorService executor = Executors.newFixedThreadPool(2);
    try {
      // A: 공연 행을 잠그고 고친 뒤, 커밋하지 않고 멈춰 있는다
      final Future<?> first =
          executor.submit(
              () ->
                  transactionTemplate.executeWithoutResult(
                      status -> {
                        Concert concert =
                            concertRepository.findByIdAndDeletedAtIsNull(concertId).orElseThrow();
                        concert.update(
                            "먼저 고친 제목",
                            List.of(Genre.ROCK),
                            null,
                            3,
                            PERFORM_DATE,
                            null,
                            null,
                            null,
                            null,
                            null,
                            null,
                            null,
                            null,
                            null,
                            1L);
                        firstLocked.countDown();
                        awaitQuietly(releaseFirst);
                      }));
      assertThat(firstLocked.await(10, TimeUnit.SECONDS)).isTrue();

      // B: A와 같은 버전(0)을 보고 고친 요청
      Future<?> second =
          executor.submit(() -> concertService.update(concertId, userId, request("나중에 고친 제목", 0L)));

      // 락이 없으면 B는 A를 기다리지 않고 바로 끝난다
      Thread.sleep(500);
      assertThat(second.isDone()).as("B는 A의 행 잠금을 기다려야 한다").isFalse();

      releaseFirst.countDown();
      first.get(10, TimeUnit.SECONDS);
      assertThatThrownBy(() -> second.get(10, TimeUnit.SECONDS))
          .isInstanceOf(ExecutionException.class)
          .cause()
          .isInstanceOf(BusinessException.class)
          .extracting("errorCode")
          .isEqualTo(ConcertErrorCode.CONCERT_MODIFIED_BY_OTHER);
    } finally {
      releaseFirst.countDown();
      executor.shutdownNow();
    }

    Concert result = concertRepository.findById(concertId).orElseThrow();
    assertThat(result.getTitle()).isEqualTo("먼저 고친 제목");
    assertThat(result.getVersion()).isEqualTo(1L);
  }

  @Test
  @DisplayName("팀 합류가 끝나기 전에 보낸 순서 변경은 기다렸다가 합류 뒤의 목록과 비교해 CONCERT_014를 받는다")
  void reorderWaitsForConcurrentJoinThenConflicts() throws Exception {
    user = userRepository.saveAndFlush(User.signUp());
    band = bandRepository.saveAndFlush(BandFixture.band());
    guestBand = bandRepository.saveAndFlush(BandFixture.band());
    member = bandMemberRepository.saveAndFlush(BandMember.leader(band, user, LocalDateTime.now()));
    Concert saved = concertRepository.saveAndFlush(ConcertFixture.concert(band.getId()));
    concertTeamRepository.saveAndFlush(
        ConcertTeam.builder().concert(saved).bandId(band.getId()).lineupOrder(1).build());
    final Long userId = user.getId();
    final Long hostBandId = band.getId();
    final Long guestBandId = guestBand.getId();
    Long concertId = saved.getId();
    CountDownLatch joinLocked = new CountDownLatch(1);
    CountDownLatch releaseJoin = new CountDownLatch(1);
    ExecutorService executor = Executors.newFixedThreadPool(2);
    try {
      // A: 공연 행을 잠그고 게스트 팀을 합류시킨 뒤, 커밋하지 않고 멈춰 있는다
      final Future<?> join =
          executor.submit(
              () ->
                  transactionTemplate.executeWithoutResult(
                      status -> {
                        Concert concert =
                            concertRepository.findByIdAndDeletedAtIsNull(concertId).orElseThrow();
                        concertTeamRepository.save(
                            ConcertTeam.builder().concert(concert).bandId(guestBandId).build());
                        joinLocked.countDown();
                        awaitQuietly(releaseJoin);
                      }));
      assertThat(joinLocked.await(10, TimeUnit.SECONDS)).isTrue();

      // B: 합류 전 목록(주최 팀 하나)으로 순서를 바꾸려는 요청
      Future<?> reorder =
          executor.submit(
              () ->
                  concertService.reorderLineup(
                      concertId, userId, new LineupReorderRequest(List.of(hostBandId))));

      // 락이 없으면 B는 A를 기다리지 않고 바로 끝난다
      Thread.sleep(500);
      assertThat(reorder.isDone()).as("B는 A의 행 잠금을 기다려야 한다").isFalse();

      releaseJoin.countDown();
      join.get(10, TimeUnit.SECONDS);
      assertThatThrownBy(() -> reorder.get(10, TimeUnit.SECONDS))
          .isInstanceOf(ExecutionException.class)
          .cause()
          .isInstanceOf(BusinessException.class)
          .extracting("errorCode")
          .isEqualTo(ConcertErrorCode.LINEUP_CHANGED);
    } finally {
      releaseJoin.countDown();
      executor.shutdownNow();
    }

    List<ConcertTeam> teams = concertTeamRepository.findAll();
    assertThat(teams).hasSize(2);
    assertThat(teams)
        .filteredOn(team -> team.getBandId().equals(hostBandId))
        .extracting(ConcertTeam::getLineupOrder)
        .containsExactly(1);
  }

  @Test
  @DisplayName("같은 팀을 동시에 빼면 뒤 요청은 앞 요청이 끝날 때까지 기다렸다가 CONCERT_007을 받는다")
  void concurrentRemoveSameTeamWaitsThenNotParticipating() throws Exception {
    user = userRepository.saveAndFlush(User.signUp());
    band = bandRepository.saveAndFlush(BandFixture.band());
    guestBand = bandRepository.saveAndFlush(BandFixture.band());
    member = bandMemberRepository.saveAndFlush(BandMember.leader(band, user, LocalDateTime.now()));
    Concert saved = concertRepository.saveAndFlush(ConcertFixture.concert(band.getId()));
    concertTeamRepository.saveAndFlush(
        ConcertTeam.builder().concert(saved).bandId(band.getId()).lineupOrder(1).build());
    concertTeamRepository.saveAndFlush(
        ConcertTeam.builder().concert(saved).bandId(guestBand.getId()).lineupOrder(2).build());
    final Long userId = user.getId();
    final Long guestBandId = guestBand.getId();
    Long concertId = saved.getId();
    CountDownLatch firstLocked = new CountDownLatch(1);
    CountDownLatch releaseFirst = new CountDownLatch(1);
    ExecutorService executor = Executors.newFixedThreadPool(2);
    try {
      // A: 공연 행을 잠그고 게스트 팀을 뺀 뒤, 커밋하지 않고 멈춰 있는다
      final Future<?> first =
          executor.submit(
              () ->
                  transactionTemplate.executeWithoutResult(
                      status -> {
                        concertRepository.findByIdAndDeletedAtIsNull(concertId).orElseThrow();
                        concertTeamRepository
                            .findByConcertIdAndBandId(concertId, guestBandId)
                            .orElseThrow()
                            .kick();
                        firstLocked.countDown();
                        awaitQuietly(releaseFirst);
                      }));
      assertThat(firstLocked.await(10, TimeUnit.SECONDS)).isTrue();

      // B: 같은 팀을 빼려는 요청
      Future<?> second =
          executor.submit(() -> concertService.removeTeam(concertId, guestBandId, userId));

      // 락이 없으면 B는 A를 기다리지 않고 바로 끝난다
      Thread.sleep(500);
      assertThat(second.isDone()).as("B는 A의 행 잠금을 기다려야 한다").isFalse();

      releaseFirst.countDown();
      first.get(10, TimeUnit.SECONDS);
      assertThatThrownBy(() -> second.get(10, TimeUnit.SECONDS))
          .isInstanceOf(ExecutionException.class)
          .cause()
          .isInstanceOf(BusinessException.class)
          .extracting("errorCode")
          .isEqualTo(ConcertErrorCode.TEAM_NOT_PARTICIPATING);
    } finally {
      releaseFirst.countDown();
      executor.shutdownNow();
    }

    assertThat(concertTeamRepository.findByConcertIdAndBandId(concertId, guestBandId))
        .get()
        .extracting(ConcertTeam::getStatus)
        .isEqualTo(ConcertTeamStatus.KICKED);
  }

  @Test
  @DisplayName("판매를 시작하는 중에 삭제하면 삭제는 기다렸다가 CONCERT_009를 받고 공연은 남는다")
  void concurrentDeleteWaitsForSellingThenRejected() throws Exception {
    user = userRepository.saveAndFlush(User.signUp());
    band = bandRepository.saveAndFlush(BandFixture.band());
    member = bandMemberRepository.saveAndFlush(BandMember.leader(band, user, LocalDateTime.now()));
    Concert saved = concertRepository.saveAndFlush(ConcertFixture.concert(band.getId()));
    concertTeamRepository.saveAndFlush(
        ConcertTeam.builder().concert(saved).bandId(band.getId()).lineupOrder(1).build());
    final Long userId = user.getId();
    Long concertId = saved.getId();
    CountDownLatch firstLocked = new CountDownLatch(1);
    CountDownLatch releaseFirst = new CountDownLatch(1);
    ExecutorService executor = Executors.newFixedThreadPool(2);
    try {
      // A: 공연 행을 잠그고 판매를 시작한 뒤(티켓 신청 페이지 생성), 커밋하지 않고 멈춰 있는다
      final Future<?> first =
          executor.submit(
              () ->
                  transactionTemplate.executeWithoutResult(
                      status -> {
                        concertRepository
                            .findByIdAndDeletedAtIsNull(concertId)
                            .orElseThrow()
                            .startSelling();
                        firstLocked.countDown();
                        awaitQuietly(releaseFirst);
                      }));
      assertThat(firstLocked.await(10, TimeUnit.SECONDS)).isTrue();

      // B: 같은 공연을 삭제하려는 요청
      Future<?> second = executor.submit(() -> concertService.delete(concertId, userId));

      // 락이 없으면 B는 A를 기다리지 않고 PREPARING으로 보고 삭제해 버린다
      Thread.sleep(500);
      assertThat(second.isDone()).as("B는 A의 행 잠금을 기다려야 한다").isFalse();

      releaseFirst.countDown();
      first.get(10, TimeUnit.SECONDS);
      assertThatThrownBy(() -> second.get(10, TimeUnit.SECONDS))
          .isInstanceOf(ExecutionException.class)
          .cause()
          .isInstanceOf(BusinessException.class)
          .extracting("errorCode")
          .isEqualTo(ConcertErrorCode.SELLING_CONCERT_NOT_DELETABLE);
    } finally {
      releaseFirst.countDown();
      executor.shutdownNow();
    }

    assertThat(concertRepository.findById(concertId))
        .get()
        .extracting(Concert::getDeletedAt)
        .isNull();
  }

  @Test
  @DisplayName("공고 수정이 끝나기 전에 보낸 공연 날짜 변경은 기다렸다가 바뀐 마감일과 비교해 CONCERT_011을 받는다")
  void concertUpdateWaitsForRecruitPostUpdateThenRejected() throws Exception {
    user = userRepository.saveAndFlush(User.signUp());
    band = bandRepository.saveAndFlush(BandFixture.band());
    member = bandMemberRepository.saveAndFlush(BandMember.leader(band, user, LocalDateTime.now()));
    Concert saved = concertRepository.saveAndFlush(ConcertFixture.concert(band.getId()));
    concertTeamRepository.saveAndFlush(
        ConcertTeam.builder().concert(saved).bandId(band.getId()).build());
    // 마감일 12/1, 공연 12/20
    RecruitPost post = recruitPostRepository.saveAndFlush(RecruitPostFixture.recruitPost(saved));
    final Long userId = user.getId();
    Long concertId = saved.getId();
    Long postId = post.getId();
    LocalDate newDeadline = LocalDate.of(2999, 12, 18);
    CountDownLatch firstLocked = new CountDownLatch(1);
    CountDownLatch releaseFirst = new CountDownLatch(1);
    ExecutorService executor = Executors.newFixedThreadPool(2);
    try {
      // A: 공고 수정. 공고 행을 잠그고 마감일을 12/18로 고친 뒤 커밋하지 않고 멈춰 있는다
      final Future<?> first =
          executor.submit(
              () ->
                  transactionTemplate.executeWithoutResult(
                      status -> {
                        RecruitPost locked =
                            recruitPostRepository.findByIdAndDeletedAtIsNull(postId).orElseThrow();
                        locked.update(
                            locked.getWantedCareerLevel(),
                            locked.getTeamTypes(),
                            newDeadline,
                            locked.getDescription());
                        firstLocked.countDown();
                        awaitQuietly(releaseFirst);
                      }));
      assertThat(firstLocked.await(10, TimeUnit.SECONDS)).isTrue();

      // B: 공연 날짜를 12/12로 당긴다. 옛 마감일(12/1)만 보면 통과하지만 A가 끝난 뒤의 12/18로는 거절돼야 한다
      Future<?> second =
          executor.submit(
              () ->
                  concertService.update(
                      concertId, userId, request("제목", LocalDate.of(2999, 12, 12), 0L)));

      // 락이 없으면 B는 A를 기다리지 않고 바로 끝난다
      Thread.sleep(500);
      assertThat(second.isDone()).as("B는 A의 공고 행 잠금을 기다려야 한다").isFalse();

      releaseFirst.countDown();
      first.get(10, TimeUnit.SECONDS);
      assertThatThrownBy(() -> second.get(10, TimeUnit.SECONDS))
          .isInstanceOf(ExecutionException.class)
          .cause()
          .isInstanceOf(BusinessException.class)
          .extracting("errorCode")
          .isEqualTo(ConcertErrorCode.PERFORM_DATE_BEFORE_RECRUIT_DEADLINE);
    } finally {
      releaseFirst.countDown();
      executor.shutdownNow();
    }

    assertThat(concertRepository.findById(concertId).orElseThrow().getPerformDate())
        .isEqualTo(PERFORM_DATE);
    assertThat(recruitPostRepository.findById(postId).orElseThrow().getDeadline())
        .isEqualTo(newDeadline);
  }

  private static void awaitQuietly(CountDownLatch latch) {
    try {
      latch.await(10, TimeUnit.SECONDS);
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
    }
  }
}
