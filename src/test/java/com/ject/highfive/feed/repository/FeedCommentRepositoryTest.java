package com.ject.highfive.feed.repository;

import static org.assertj.core.api.Assertions.assertThat;

import com.ject.highfive.band.repository.BandRepository;
import com.ject.highfive.concert.repository.ConcertRepository;
import com.ject.highfive.feed.entity.FeedComment;
import com.ject.highfive.feed.entity.FeedPost;
import com.ject.highfive.feed.entity.FeedVisibility;
import com.ject.highfive.support.BandFixture;
import com.ject.highfive.support.ConcertFixture;
import com.ject.highfive.support.FeedFixture;
import com.ject.highfive.support.MySqlRepositoryTest;
import com.ject.highfive.user.entity.User;
import com.ject.highfive.user.repository.UserRepository;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.jpa.test.autoconfigure.TestEntityManager;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;

@MySqlRepositoryTest
class FeedCommentRepositoryTest {

  @Autowired FeedCommentRepository commentRepository;
  @Autowired FeedPostRepository feedPostRepository;
  @Autowired ConcertRepository concertRepository;
  @Autowired BandRepository bandRepository;
  @Autowired UserRepository userRepository;
  @Autowired TestEntityManager em;

  private Long userId;
  private Long feedId;
  private Long otherFeedId;

  @BeforeEach
  void saveBase() {
    userId = userRepository.saveAndFlush(User.signUp()).getId();
    Long bandId = bandRepository.saveAndFlush(BandFixture.band()).getId();
    Long concertId = concertRepository.saveAndFlush(ConcertFixture.concert(bandId)).getId();
    feedId = saveFeed(concertId, bandId).getId();
    otherFeedId = saveFeed(concertId, bandId).getId();
  }

  private FeedPost saveFeed(Long concertId, Long bandId) {
    return feedPostRepository.saveAndFlush(
        FeedFixture.feed(concertId, userId, FeedVisibility.ALL, Set.of(bandId)));
  }

  private FeedComment saveComment(Long postId, String body) {
    return commentRepository.saveAndFlush(
        FeedComment.builder().postId(postId).authorUserId(userId).body(body).build());
  }

  @Test
  @DisplayName("countByPostIds: 글별 댓글 수를 한 번에 센다. 댓글이 없는 글은 행이 없다")
  void countsByPostIds() {
    saveComment(feedId, "하나");
    saveComment(feedId, "둘");

    List<PostCount> counts = commentRepository.countByPostIds(List.of(feedId, otherFeedId));

    assertThat(counts).hasSize(1);
    assertThat(counts.get(0).getPostId()).isEqualTo(feedId);
    assertThat(counts.get(0).getCount()).isEqualTo(2L);
  }

  @Test
  @DisplayName("댓글을 저장하면 id와 작성 시각이 채워진다")
  void savesWithCreatedAt() {
    FeedComment saved = saveComment(feedId, "확인했습니다!");

    assertThat(saved.getId()).isNotNull();
    assertThat(saved.getCreatedAt()).isNotNull();
  }

  @Test
  @DisplayName("글별 댓글은 id 오름차순(오래된순)으로 페이지 단위로 읽힌다")
  void findsByPostOldestFirstPaged() {
    FeedComment first = saveComment(feedId, "첫째");
    FeedComment second = saveComment(feedId, "둘째");
    saveComment(feedId, "셋째");
    saveComment(otherFeedId, "다른 글");

    var page = commentRepository.findByPostId(feedId, PageRequest.of(0, 2, Sort.by("id")));

    assertThat(page.getContent())
        .extracting(FeedComment::getId)
        .containsExactly(first.getId(), second.getId());
    assertThat(page.getTotalElements()).isEqualTo(3);
    assertThat(page.hasNext()).isTrue();
  }

  @Test
  @DisplayName("다른 글의 댓글 id로는 찾을 수 없다")
  void findByIdAndPostIdIgnoresOtherPost() {
    FeedComment comment = saveComment(otherFeedId, "다른 글");

    assertThat(commentRepository.findByIdAndPostId(comment.getId(), feedId)).isEmpty();
    assertThat(commentRepository.findByIdAndPostId(comment.getId(), otherFeedId)).isPresent();
  }

  @Test
  @DisplayName("글을 지우면 그 글의 댓글이 CASCADE로 모두 사라지고 다른 글의 댓글은 남는다")
  void deletingFeedCascadesToComments() {
    saveComment(feedId, "지워질 댓글");
    final Long remainingId = saveComment(otherFeedId, "남는 댓글").getId();

    feedPostRepository.deleteById(feedId);
    em.flush();
    em.clear();

    assertThat(commentRepository.findAll())
        .extracting(FeedComment::getId)
        .containsExactly(remainingId);
  }
}
