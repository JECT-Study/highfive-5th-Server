package com.ject.highfive.feed.repository;

import static org.assertj.core.api.Assertions.assertThat;

import com.ject.highfive.band.entity.Band;
import com.ject.highfive.band.repository.BandRepository;
import com.ject.highfive.concert.repository.ConcertRepository;
import com.ject.highfive.feed.entity.FeedVisibility;
import com.ject.highfive.support.BandFixture;
import com.ject.highfive.support.ConcertFixture;
import com.ject.highfive.support.FeedFixture;
import com.ject.highfive.support.MySqlIntegrationTest;
import com.ject.highfive.user.entity.User;
import com.ject.highfive.user.repository.UserRepository;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.support.TransactionTemplate;

// 같은 사용자의 PUT이 동시에 와도 PK 위반 없이 행이 하나만 남아야 한다 (insert의 ON DUPLICATE KEY UPDATE가 있는 이유)
@MySqlIntegrationTest
class FeedReactionConcurrencyTest {

  private static final int THREADS = 8;

  @Autowired FeedReactionRepository reactionRepository;
  @Autowired FeedPostRepository feedPostRepository;
  @Autowired ConcertRepository concertRepository;
  @Autowired BandRepository bandRepository;
  @Autowired UserRepository userRepository;
  @Autowired TransactionTemplate transactionTemplate;

  private final ExecutorService executor = Executors.newFixedThreadPool(THREADS);
  private Band band;
  private User user;

  // 글을 지우면 반응이 CASCADE로 함께 지워진다
  @AfterEach
  void cleanUp() {
    executor.shutdownNow();
    feedPostRepository.deleteAll();
    concertRepository.deleteAll();
    if (band != null) {
      bandRepository.delete(band);
    }
    if (user != null) {
      userRepository.delete(user);
    }
  }

  @Test
  @DisplayName("같은 사용자가 같은 글에 동시에 하트를 눌러도 모두 성공하고 행은 하나다")
  void concurrentInsertIgnoreLeavesOneRow() throws Exception {
    user = userRepository.saveAndFlush(User.signUp());
    band = bandRepository.saveAndFlush(BandFixture.band());
    Long concertId = concertRepository.saveAndFlush(ConcertFixture.concert(band.getId())).getId();
    Long feedId =
        feedPostRepository
            .saveAndFlush(
                FeedFixture.feed(concertId, user.getId(), FeedVisibility.ALL, Set.of(band.getId())))
            .getId();
    Long userId = user.getId();

    CountDownLatch start = new CountDownLatch(1);
    List<Future<?>> results = new ArrayList<>();
    for (int i = 0; i < THREADS; i++) {
      results.add(
          executor.submit(
              () -> {
                start.await();
                transactionTemplate.executeWithoutResult(
                    status -> reactionRepository.insert(feedId, userId, LocalDateTime.now()));
                return null;
              }));
    }
    start.countDown();

    for (Future<?> result : results) {
      result.get(10, TimeUnit.SECONDS); // 하나라도 PK 위반으로 던지면 여기서 실패한다
    }
    assertThat(reactionRepository.countByIdPostId(feedId)).isEqualTo(1);
  }
}
