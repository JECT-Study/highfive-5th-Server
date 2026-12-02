package com.ject.highfive.feed.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

import com.ject.highfive.feed.dto.FeedReactionResponse;
import com.ject.highfive.feed.entity.FeedVisibility;
import com.ject.highfive.feed.repository.FeedReactionRepository;
import com.ject.highfive.global.exception.AuthErrorCode;
import com.ject.highfive.global.exception.BusinessException;
import com.ject.highfive.support.FeedFixture;
import java.util.Set;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InOrder;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class FeedReactionServiceTest {

  private static final Long FEED_ID = 40L;
  private static final Long USER_ID = 9L;

  @Mock FeedAccessChecker accessChecker;
  @Mock FeedReactionRepository reactionRepository;
  @InjectMocks FeedReactionService service;

  private void givenReadable() {
    given(accessChecker.loadReadable(FEED_ID, USER_ID))
        .willReturn(FeedFixture.feed(12L, 7L, FeedVisibility.ALL, Set.of(3L)));
  }

  @Test
  @DisplayName("누르면 insertIgnore 뒤의 개수를 돌려준다")
  void reactInsertsThenCounts() {
    givenReadable();
    given(reactionRepository.countByIdPostId(FEED_ID)).willReturn(6L);

    FeedReactionResponse response = service.react(FEED_ID, USER_ID);

    assertThat(response.reactionCount()).isEqualTo(6);
    InOrder order = inOrder(reactionRepository);
    order.verify(reactionRepository).insertIgnore(FEED_ID, USER_ID);
    order.verify(reactionRepository).countByIdPostId(FEED_ID);
  }

  @Test
  @DisplayName("이미 눌렀어도(insertIgnore가 0행) 예외 없이 같은 개수를 돌려준다")
  void reactIsIdempotent() {
    givenReadable();
    given(reactionRepository.insertIgnore(FEED_ID, USER_ID)).willReturn(0);
    given(reactionRepository.countByIdPostId(FEED_ID)).willReturn(6L);

    assertThat(service.react(FEED_ID, USER_ID).reactionCount()).isEqualTo(6);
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
    given(accessChecker.loadReadable(FEED_ID, USER_ID))
        .willThrow(new BusinessException(AuthErrorCode.FORBIDDEN));

    assertThatThrownBy(() -> service.react(FEED_ID, USER_ID)).isInstanceOf(BusinessException.class);
    assertThatThrownBy(() -> service.cancel(FEED_ID, USER_ID))
        .isInstanceOf(BusinessException.class);
    verify(reactionRepository, never()).insertIgnore(any(), any());
    verify(reactionRepository, never()).deleteByPostAndUser(any(), any());
    verifyNoInteractions(reactionRepository);
  }
}
