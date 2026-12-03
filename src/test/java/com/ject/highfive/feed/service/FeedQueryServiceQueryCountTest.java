package com.ject.highfive.feed.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.ject.highfive.band.entity.Band;
import com.ject.highfive.band.entity.BandMember;
import com.ject.highfive.band.repository.BandMemberRepository;
import com.ject.highfive.band.repository.BandRepository;
import com.ject.highfive.concert.entity.Concert;
import com.ject.highfive.concert.entity.ConcertTeam;
import com.ject.highfive.concert.repository.ConcertRepository;
import com.ject.highfive.concert.repository.ConcertTeamRepository;
import com.ject.highfive.feed.dto.FeedListItemResponse;
import com.ject.highfive.feed.entity.FeedAttachment;
import com.ject.highfive.feed.entity.FeedComment;
import com.ject.highfive.feed.entity.FeedPost;
import com.ject.highfive.feed.entity.FeedScope;
import com.ject.highfive.feed.entity.FeedSort;
import com.ject.highfive.feed.entity.FeedVisibility;
import com.ject.highfive.feed.repository.FeedCommentRepository;
import com.ject.highfive.feed.repository.FeedPostRepository;
import com.ject.highfive.global.common.response.PageResponse;
import com.ject.highfive.support.BandFixture;
import com.ject.highfive.support.ConcertFixture;
import com.ject.highfive.support.MySqlIntegrationTest;
import com.ject.highfive.user.entity.User;
import com.ject.highfive.user.repository.UserRepository;
import jakarta.persistence.EntityManagerFactory;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Set;
import org.hibernate.SessionFactory;
import org.hibernate.stat.Statistics;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

// 글이 늘어도 목록 조회의 쿼리 수가 늘지 않는지(N+1 없음) 실제 MySQL에서 센다 (스펙 3.6)
@MySqlIntegrationTest
class FeedQueryServiceQueryCountTest {

  @Autowired FeedQueryService queryService;
  @Autowired FeedPostRepository feedPostRepository;
  @Autowired FeedCommentRepository commentRepository;
  @Autowired ConcertRepository concertRepository;
  @Autowired ConcertTeamRepository concertTeamRepository;
  @Autowired BandRepository bandRepository;
  @Autowired BandMemberRepository bandMemberRepository;
  @Autowired UserRepository userRepository;
  @Autowired JdbcTemplate jdbcTemplate;
  @Autowired EntityManagerFactory entityManagerFactory;

  private User user;
  private Band band;

  @BeforeEach
  void saveMemberOfParticipatingBand() {
    user = userRepository.saveAndFlush(User.signUp());
    band = bandRepository.saveAndFlush(BandFixture.band());
    bandMemberRepository.saveAndFlush(BandMember.leader(band, user, LocalDateTime.now()));
  }

  @AfterEach
  void cleanUp() {
    jdbcTemplate.update("delete from feed_reactions");
    commentRepository.deleteAll();
    feedPostRepository.deleteAll();
    concertTeamRepository.deleteAll();
    concertRepository.deleteAll();
    bandMemberRepository.deleteAll();
    bandRepository.delete(band);
    userRepository.delete(user);
  }

  // 글마다 사진 1장·댓글 1개·반응 1개
  private Concert saveConcertWithFeeds(int feedCount) {
    Concert concert = concertRepository.saveAndFlush(ConcertFixture.concert(band.getId()));
    concertTeamRepository.saveAndFlush(
        ConcertTeam.builder().concert(concert).bandId(band.getId()).lineupOrder(1).build());
    for (int i = 0; i < feedCount; i++) {
      FeedPost post =
          feedPostRepository.saveAndFlush(
              FeedPost.builder()
                  .concertId(concert.getId())
                  .authorUserId(user.getId())
                  .notice(false)
                  .visibility(FeedVisibility.ALL)
                  .title("제목" + i)
                  .body("본문" + i)
                  .bandIds(Set.of(band.getId()))
                  .attachments(List.of(FeedAttachment.image("feed/" + i + ".jpg", 0)))
                  .links(List.of())
                  .build());
      commentRepository.saveAndFlush(
          FeedComment.builder().postId(post.getId()).authorUserId(user.getId()).body("댓글").build());
      jdbcTemplate.update(
          "insert into feed_reactions (post_id, user_id, created_at) values (?, ?, now())",
          post.getId(),
          user.getId());
    }
    return concert;
  }

  private long statementsFor(Concert concert, int expectedFeeds) {
    Statistics statistics = entityManagerFactory.unwrap(SessionFactory.class).getStatistics();
    boolean previouslyEnabled = statistics.isStatisticsEnabled();
    statistics.setStatisticsEnabled(true);
    statistics.clear();
    try {
      PageResponse<FeedListItemResponse> response =
          queryService.list(concert.getId(), user.getId(), FeedScope.ALL, FeedSort.LATEST, 1, 50);
      assertThat(response.content()).hasSize(expectedFeeds);
      assertThat(response.content())
          .allSatisfy(
              item -> {
                assertThat(item.thumbnailUrl()).endsWith(".jpg");
                assertThat(item.commentCount()).isEqualTo(1);
                assertThat(item.reactionCount()).isEqualTo(1);
                assertThat(item.isReacted()).isTrue();
                assertThat(item.bands()).hasSize(1);
                assertThat(item.author().userId()).isEqualTo(user.getId());
              });
      return statistics.getPrepareStatementCount();
    } finally {
      statistics.setStatisticsEnabled(previouslyEnabled);
    }
  }

  @Test
  @DisplayName("글이 2개일 때와 20개일 때 목록의 쿼리 수가 같다")
  void statementCountDoesNotGrowWithFeedCount() {
    Concert small = saveConcertWithFeeds(2);
    Concert large = saveConcertWithFeeds(20);

    long smallCount = statementsFor(small, 2);
    long largeCount = statementsFor(large, 20);

    assertThat(largeCount).isEqualTo(smallCount);
  }
}
