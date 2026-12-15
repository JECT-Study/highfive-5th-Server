package com.ject.highfive.feed.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.willThrow;
import static org.mockito.Mockito.verifyNoInteractions;

import com.ject.highfive.concert.exception.ConcertErrorCode;
import com.ject.highfive.concert.repository.ConcertRepository;
import com.ject.highfive.concert.service.ConcertPermissionChecker;
import com.ject.highfive.feed.entity.FeedPost;
import com.ject.highfive.feed.entity.FeedVisibility;
import com.ject.highfive.feed.repository.FeedPostRepository;
import com.ject.highfive.global.exception.AuthErrorCode;
import com.ject.highfive.global.exception.BusinessException;
import com.ject.highfive.support.ConcertFixture;
import com.ject.highfive.support.FeedFixture;
import com.ject.highfive.support.TestClock;
import java.time.Clock;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class FeedAccessCheckerTest {

  private static final Long CONCERT_ID = 12L;
  private static final Long FEED_ID = 40L;
  private static final Long USER_ID = 9L;
  private static final Long BAND_A = 3L;
  private static final Long BAND_B = 4L;

  @Mock FeedPostRepository feedPostRepository;
  @Mock ConcertRepository concertRepository;
  @Mock ConcertPermissionChecker concertPermissionChecker;
  @Spy Clock clock = TestClock.fixed();
  @InjectMocks FeedAccessChecker checker;

  private FeedPost givenFeed(FeedVisibility visibility, Set<Long> feedBandIds) {
    FeedPost feed = FeedFixture.feed(CONCERT_ID, 7L, visibility, feedBandIds);
    given(feedPostRepository.findById(FEED_ID)).willReturn(Optional.of(feed));
    return feed;
  }

  private void givenConcertExists() {
    given(concertRepository.findWithoutLockByIdAndDeletedAtIsNull(CONCERT_ID))
        .willReturn(Optional.of(ConcertFixture.concert()));
  }

  private void givenMyBands(Set<Long> myBandIds) {
    given(concertPermissionChecker.checkParticipant(CONCERT_ID, USER_ID)).willReturn(myBandIds);
  }

  @Test
  @DisplayName("글이 없으면 404 CONCERT_004이고 공연·권한은 보지 않는다")
  void feedMissing() {
    given(feedPostRepository.findById(FEED_ID)).willReturn(Optional.empty());

    assertThatThrownBy(() -> checker.loadReadable(FEED_ID, USER_ID))
        .isInstanceOfSatisfying(
            BusinessException.class,
            e -> assertThat(e.getErrorCode()).isEqualTo(ConcertErrorCode.FEED_NOT_FOUND));
    verifyNoInteractions(concertRepository, concertPermissionChecker);
  }

  @Test
  @DisplayName("공연이 없거나 삭제됐으면 404 CONCERT_001이 403보다 먼저다")
  void concertMissingBeforeForbidden() {
    givenFeed(FeedVisibility.ALL, Set.of(BAND_A));
    given(concertRepository.findWithoutLockByIdAndDeletedAtIsNull(CONCERT_ID))
        .willReturn(Optional.empty());

    assertThatThrownBy(() -> checker.loadReadable(FEED_ID, USER_ID))
        .isInstanceOfSatisfying(
            BusinessException.class,
            e -> assertThat(e.getErrorCode()).isEqualTo(ConcertErrorCode.CONCERT_NOT_FOUND));
    verifyNoInteractions(concertPermissionChecker);
  }

  @Test
  @DisplayName("참여 팀 멤버가 아니면 403 AUTH_005")
  void notParticipant() {
    givenFeed(FeedVisibility.ALL, Set.of(BAND_A));
    givenConcertExists();
    willThrow(new BusinessException(AuthErrorCode.FORBIDDEN))
        .given(concertPermissionChecker)
        .checkParticipant(CONCERT_ID, USER_ID);

    assertThatThrownBy(() -> checker.loadReadable(FEED_ID, USER_ID))
        .isInstanceOfSatisfying(
            BusinessException.class,
            e -> assertThat(e.getErrorCode()).isEqualTo(AuthErrorCode.FORBIDDEN));
  }

  @Test
  @DisplayName("ALL 글은 참여 팀 멤버면 어느 밴드든 통과한다")
  void allVisibleToAnyParticipant() {
    FeedPost feed = givenFeed(FeedVisibility.ALL, Set.of(BAND_A));
    givenConcertExists();
    givenMyBands(Set.of(BAND_B));

    assertThat(checker.loadReadable(FEED_ID, USER_ID)).isSameAs(feed);
  }

  @Test
  @DisplayName("TEAM 글은 공개 대상 밴드와 내 참여 밴드가 하나라도 겹치면 통과한다")
  void teamVisibleToTargetBandMember() {
    FeedPost feed = givenFeed(FeedVisibility.TEAM, Set.of(BAND_A));
    givenConcertExists();
    givenMyBands(Set.of(BAND_A, BAND_B));

    assertThat(checker.loadReadable(FEED_ID, USER_ID)).isSameAs(feed);
  }

  @Test
  @DisplayName("TEAM 글은 참여 팀 멤버여도 공개 대상 밴드의 멤버가 아니면 403 AUTH_005")
  void teamHiddenFromOtherBand() {
    givenFeed(FeedVisibility.TEAM, Set.of(BAND_A));
    givenConcertExists();
    givenMyBands(Set.of(BAND_B));

    assertThatThrownBy(() -> checker.loadReadable(FEED_ID, USER_ID))
        .isInstanceOfSatisfying(
            BusinessException.class,
            e -> assertThat(e.getErrorCode()).isEqualTo(AuthErrorCode.FORBIDDEN));
  }

  @Test
  @DisplayName("loadExisting은 참여 팀 멤버 여부를 보지 않는다 (삭제용)")
  void loadExistingSkipsMembership() {
    FeedPost feed = givenFeed(FeedVisibility.TEAM, Set.of(BAND_A));
    givenConcertExists();

    assertThat(checker.loadExisting(FEED_ID)).isSameAs(feed);
    verifyNoInteractions(concertPermissionChecker);
  }

  private void givenConcertEnded() {
    given(concertRepository.findWithoutLockByIdAndDeletedAtIsNull(CONCERT_ID))
        .willReturn(Optional.of(ConcertFixture.endedConcert()));
  }

  @Test
  @DisplayName("loadWritable: 끝난 공연이면 409 CONCERT_017")
  void loadWritableEndedConcertRejected() {
    givenFeed(FeedVisibility.ALL, Set.of(BAND_A));
    givenConcertEnded();
    givenMyBands(Set.of(BAND_A));

    assertThatThrownBy(() -> checker.loadWritable(FEED_ID, USER_ID))
        .isInstanceOfSatisfying(
            BusinessException.class,
            e -> assertThat(e.getErrorCode()).isEqualTo(ConcertErrorCode.CONCERT_ENDED));
  }

  @Test
  @DisplayName("loadWritable: 끝난 공연이어도 공개 대상 밴드의 멤버가 아니면 403이 먼저다")
  void loadWritableForbiddenBeforeEnded() {
    givenFeed(FeedVisibility.TEAM, Set.of(BAND_A));
    givenConcertEnded();
    givenMyBands(Set.of(BAND_B));

    assertThatThrownBy(() -> checker.loadWritable(FEED_ID, USER_ID))
        .isInstanceOfSatisfying(
            BusinessException.class,
            e -> assertThat(e.getErrorCode()).isEqualTo(AuthErrorCode.FORBIDDEN));
  }

  @Test
  @DisplayName("loadWritable: 진행 중인 공연이면 loadReadable과 같이 글을 돌려준다")
  void loadWritablePassesForOngoingConcert() {
    FeedPost feed = givenFeed(FeedVisibility.ALL, Set.of(BAND_A));
    givenConcertExists();
    givenMyBands(Set.of(BAND_B));

    assertThat(checker.loadWritable(FEED_ID, USER_ID)).isSameAs(feed);
  }
}
