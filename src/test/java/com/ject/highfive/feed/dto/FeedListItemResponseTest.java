package com.ject.highfive.feed.dto;

import static org.assertj.core.api.Assertions.assertThat;

import com.ject.highfive.feed.entity.FeedPost;
import com.ject.highfive.feed.entity.FeedVisibility;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

class FeedListItemResponseTest {

  private static final FeedAuthorResponse AUTHOR = new FeedAuthorResponse(7L, "기타리스트", null);

  private FeedPost post(String body) {
    FeedPost post =
        FeedPost.builder()
            .concertId(12L)
            .authorUserId(7L)
            .notice(false)
            .visibility(FeedVisibility.ALL)
            .title("제목")
            .body(body)
            .bandIds(Set.of(3L))
            .attachments(List.of())
            .links(List.of())
            .build();
    ReflectionTestUtils.setField(post, "id", 40L);
    ReflectionTestUtils.setField(post, "createdAt", LocalDateTime.of(2026, 11, 11, 10, 20));
    return post;
  }

  private FeedListItemResponse item(String body, Long loginUserId) {
    return FeedListItemResponse.of(
        post(body),
        null,
        AUTHOR,
        List.of(new FeedBandResponse(3L, "새벽세시")),
        3,
        5,
        true,
        loginUserId);
  }

  @Test
  @DisplayName("본문이 100자를 넘으면 앞 100자만, 정확히 100자·100자 미만은 그대로 낸다")
  void bodyPreviewLimit() {
    assertThat(item("가".repeat(101), 9L).bodyPreview()).isEqualTo("가".repeat(100));
    assertThat(item("가".repeat(100), 9L).bodyPreview()).isEqualTo("가".repeat(100));
    assertThat(item("짧은 본문", 9L).bodyPreview()).isEqualTo("짧은 본문");
  }

  @Test
  @DisplayName("이모지 같은 서로게이트 쌍이 100자 경계에 걸려도 깨지지 않는다")
  void bodyPreviewKeepsSurrogatePairs() {
    String body = "a".repeat(99) + "😀" + "b".repeat(10);

    assertThat(item(body, 9L).bodyPreview()).isEqualTo("a".repeat(99) + "😀");
  }

  @Test
  @DisplayName("isMine은 로그인 사용자가 작성자일 때만 true, 필드는 글에서 그대로 옮긴다")
  void mapsFields() {
    FeedListItemResponse mine = item("본문", 7L);
    FeedListItemResponse others = item("본문", 9L);

    assertThat(mine.isMine()).isTrue();
    assertThat(others.isMine()).isFalse();
    assertThat(mine.feedId()).isEqualTo(40L);
    assertThat(mine.isNotice()).isFalse();
    assertThat(mine.visibility()).isEqualTo(FeedVisibility.ALL);
    assertThat(mine.commentCount()).isEqualTo(3);
    assertThat(mine.reactionCount()).isEqualTo(5);
    assertThat(mine.isReacted()).isTrue();
    assertThat(mine.thumbnailUrl()).isNull();
    assertThat(mine.createdAt()).isEqualTo(LocalDateTime.of(2026, 11, 11, 10, 20));
  }
}
