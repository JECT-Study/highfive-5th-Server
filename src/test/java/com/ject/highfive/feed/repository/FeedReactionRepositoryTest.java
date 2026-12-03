package com.ject.highfive.feed.repository;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.ject.highfive.band.repository.BandRepository;
import com.ject.highfive.concert.repository.ConcertRepository;
import com.ject.highfive.feed.entity.FeedReaction;
import com.ject.highfive.feed.entity.FeedVisibility;
import com.ject.highfive.support.BandFixture;
import com.ject.highfive.support.ConcertFixture;
import com.ject.highfive.support.FeedFixture;
import com.ject.highfive.support.MySqlRepositoryTest;
import com.ject.highfive.user.entity.User;
import com.ject.highfive.user.repository.UserRepository;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Set;
import org.assertj.core.groups.Tuple;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.jpa.test.autoconfigure.TestEntityManager;
import org.springframework.dao.DataIntegrityViolationException;

@MySqlRepositoryTest
class FeedReactionRepositoryTest {

  @Autowired FeedReactionRepository reactionRepository;
  @Autowired FeedPostRepository feedPostRepository;
  @Autowired ConcertRepository concertRepository;
  @Autowired BandRepository bandRepository;
  @Autowired UserRepository userRepository;
  @Autowired TestEntityManager em;

  private static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 3, 10, 0);

  private Long userA;
  private Long userB;
  private Long feedId;

  @BeforeEach
  void saveBase() {
    userA = userRepository.saveAndFlush(User.signUp()).getId();
    userB = userRepository.saveAndFlush(User.signUp()).getId();
    Long bandId = bandRepository.saveAndFlush(BandFixture.band()).getId();
    Long concertId = concertRepository.saveAndFlush(ConcertFixture.concert(bandId)).getId();
    feedId =
        feedPostRepository
            .saveAndFlush(FeedFixture.feed(concertId, userA, FeedVisibility.ALL, Set.of(bandId)))
            .getId();
  }

  @Test
  @DisplayName("countByPostIds·findReactedPostIds·existsByIdPostIdAndIdUserId: 반응 수와 내 반응 여부를 읽는다")
  void countsAndReactedFlags() {
    Long concertId = feedPostRepository.findById(feedId).orElseThrow().getConcertId();
    Long bandId = bandRepository.saveAndFlush(BandFixture.band()).getId();
    Long otherFeedId =
        feedPostRepository
            .saveAndFlush(FeedFixture.feed(concertId, userA, FeedVisibility.ALL, Set.of(bandId)))
            .getId();
    reactionRepository.insert(feedId, userA, NOW);
    em.clear();

    assertThat(reactionRepository.countByPostIds(List.of(feedId, otherFeedId)))
        .extracting(PostCount::getPostId, PostCount::getCount)
        .containsExactly(Tuple.tuple(feedId, 1L));
    assertThat(reactionRepository.findReactedPostIds(List.of(feedId, otherFeedId), userA))
        .containsExactly(feedId);
    assertThat(reactionRepository.findReactedPostIds(List.of(feedId, otherFeedId), userB))
        .isEmpty();
    assertThat(reactionRepository.existsByIdPostIdAndIdUserId(feedId, userA)).isTrue();
    assertThat(reactionRepository.existsByIdPostIdAndIdUserId(otherFeedId, userA)).isFalse();
  }

  @Test
  @DisplayName("같은 사용자가 두 번 눌러도 예외 없이 행은 하나다")
  void insertIsIdempotent() {
    reactionRepository.insert(feedId, userA, NOW);
    reactionRepository.insert(feedId, userA, NOW.plusMinutes(1));

    assertThat(reactionRepository.countByIdPostId(feedId)).isEqualTo(1);
  }

  @Test
  @DisplayName("없는 글에 누르면 FK 위반이 삼켜지지 않고 예외가 난다")
  void insertDoesNotSwallowForeignKeyViolation() {
    assertThatThrownBy(() -> reactionRepository.insert(feedId + 1000, userA, NOW))
        .isInstanceOf(DataIntegrityViolationException.class);
  }

  @Test
  @DisplayName("누른 시각은 넘겨 준 시각 그대로 저장된다")
  void insertStoresGivenTime() {
    reactionRepository.insert(feedId, userA, NOW);
    em.clear();

    assertThat(reactionRepository.findAll())
        .extracting(FeedReaction::getCreatedAt)
        .containsExactly(NOW);
  }

  @Test
  @DisplayName("다른 사용자의 반응은 따로 센다")
  void countsPerUser() {
    reactionRepository.insert(feedId, userA, NOW);
    reactionRepository.insert(feedId, userB, NOW);

    assertThat(reactionRepository.countByIdPostId(feedId)).isEqualTo(2);
  }

  @Test
  @DisplayName("취소하면 내 행만 지워지고, 누르지 않은 상태에서 취소해도 예외 없이 0행이다")
  void deleteIsIdempotent() {
    reactionRepository.insert(feedId, userA, NOW);
    reactionRepository.insert(feedId, userB, NOW);

    assertThat(reactionRepository.deleteByPostAndUser(feedId, userA)).isEqualTo(1);
    assertThat(reactionRepository.deleteByPostAndUser(feedId, userA)).isZero();

    assertThat(reactionRepository.countByIdPostId(feedId)).isEqualTo(1);
  }

  @Test
  @DisplayName("글을 지우면 반응이 CASCADE로 모두 사라진다")
  void deletingFeedCascadesToReactions() {
    reactionRepository.insert(feedId, userA, NOW);
    reactionRepository.insert(feedId, userB, NOW);

    feedPostRepository.deleteById(feedId);
    em.flush();
    em.clear();

    assertThat(reactionRepository.count()).isZero();
  }
}
