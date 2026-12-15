package com.ject.highfive.feed.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.verifyNoInteractions;

import com.ject.highfive.concert.exception.ConcertErrorCode;
import com.ject.highfive.feed.dto.FeedReactionResponse;
import com.ject.highfive.feed.entity.FeedVisibility;
import com.ject.highfive.feed.repository.FeedReactionRepository;
import com.ject.highfive.global.exception.AuthErrorCode;
import com.ject.highfive.global.exception.BusinessException;
import com.ject.highfive.support.FeedFixture;
import com.ject.highfive.support.TestClock;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.Set;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InOrder;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class FeedReactionServiceTest {

  private static final Long FEED_ID = 40L;
  private static final Long USER_ID = 9L;

  @Mock FeedAccessChecker accessChecker;
  @Mock FeedReactionRepository reactionRepository;
  @Spy Clock clock = TestClock.fixed();
  @InjectMocks FeedReactionService service;

  private void givenReadable() {
    given(accessChecker.loadReadable(FEED_ID, USER_ID))
        .willReturn(FeedFixture.feed(12L, 7L, FeedVisibility.ALL, Set.of(3L)));
  }

  // 누르기는 쓰기라 끝난 공연을 막는 loadWritable을 쓴다
  private void givenWritable() {
    given(accessChecker.loadWritable(FEED_ID, USER_ID))
        .willReturn(FeedFixture.feed(12L, 7L, FeedVisibility.ALL, Set.of(3L)));
  }

  @Test
  @DisplayName("누르면 앱 시계의 현재 시각으로 저장한 뒤의 개수를 돌려준다")
  void reactInsertsWithClockTimeThenCounts() {
    givenWritable();
    given(reactionRepository.countByIdPostId(FEED_ID)).willReturn(6L);

    FeedReactionResponse response = service.react(FEED_ID, USER_ID);

    assertThat(response.reactionCount()).isEqualTo(6);
    InOrder order = inOrder(reactionRepository);
    order.verify(reactionRepository).insert(FEED_ID, USER_ID, LocalDateTime.now(clock));
    order.verify(reactionRepository).countByIdPostId(FEED_ID);
  }

  @Test
  @DisplayName("취소하면 내 반응을 지운 뒤의 개수를 돌려준다")
  void cancelDeletesThenCounts() {
    givenReadable();
    given(reactionRepository.countByIdPostId(FEED_ID)).willReturn(5L);

    FeedReactionResponse response = service.cancel(FEED_ID, USER_ID);

    assertThat(response.reactionCount()).isEqualTo(5);
    InOrder order = inOrder(reactionRepository);
    order.verify(reactionRepository).deleteByPostAndUser(FEED_ID, USER_ID);
    order.verify(reactionRepository).countByIdPostId(FEED_ID);
  }

  @Test
  @DisplayName("누르지 않은 상태에서 취소해도(0행 삭제) 예외 없이 개수를 돌려준다")
  void cancelIsIdempotent() {
    givenReadable();
    given(reactionRepository.deleteByPostAndUser(FEED_ID, USER_ID)).willReturn(0);
    given(reactionRepository.countByIdPostId(FEED_ID)).willReturn(0L);

    assertThat(service.cancel(FEED_ID, USER_ID).reactionCount()).isZero();
  }

  @Test
  @DisplayName("접근 검사에서 막히면(TEAM 글의 다른 밴드 등) 반응을 건드리지 않는다")
  void stopsWhenNotReadable() {
    given(accessChecker.loadWritable(FEED_ID, USER_ID))
        .willThrow(new BusinessException(AuthErrorCode.FORBIDDEN));
    given(accessChecker.loadReadable(FEED_ID, USER_ID))
        .willThrow(new BusinessException(AuthErrorCode.FORBIDDEN));

    assertThatThrownBy(() -> service.react(FEED_ID, USER_ID)).isInstanceOf(BusinessException.class);
    assertThatThrownBy(() -> service.cancel(FEED_ID, USER_ID))
        .isInstanceOf(BusinessException.class);
    verifyNoInteractions(reactionRepository);
  }

  @Test
  @DisplayName("끝난 공연에서는 누를 수 없지만 취소는 된다")
  void reactRejectedButCancelAllowedWhenEnded() {
    given(accessChecker.loadWritable(FEED_ID, USER_ID))
        .willThrow(new BusinessException(ConcertErrorCode.CONCERT_ENDED));
    givenReadable();
    given(reactionRepository.countByIdPostId(FEED_ID)).willReturn(2L);

    assertThatThrownBy(() -> service.react(FEED_ID, USER_ID))
        .isInstanceOfSatisfying(
            BusinessException.class,
            e -> assertThat(e.getErrorCode()).isEqualTo(ConcertErrorCode.CONCERT_ENDED));
    assertThat(service.cancel(FEED_ID, USER_ID).reactionCount()).isEqualTo(2);
  }
}
