package com.ject.highfive.feed.repository;

import static org.assertj.core.api.Assertions.assertThat;

import com.ject.highfive.band.repository.BandRepository;
import com.ject.highfive.concert.entity.Concert;
import com.ject.highfive.concert.repository.ConcertRepository;
import com.ject.highfive.feed.entity.FeedAttachment;
import com.ject.highfive.feed.entity.FeedLink;
import com.ject.highfive.feed.entity.FeedPost;
import com.ject.highfive.feed.entity.FeedVisibility;
import com.ject.highfive.support.BandFixture;
import com.ject.highfive.support.ConcertFixture;
import com.ject.highfive.support.MySqlRepositoryTest;
import com.ject.highfive.user.entity.User;
import com.ject.highfive.user.repository.UserRepository;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.jpa.test.autoconfigure.TestEntityManager;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;

@MySqlRepositoryTest
class FeedPostRepositoryTest {

  @Autowired FeedPostRepository feedPostRepository;
  @Autowired ConcertRepository concertRepository;
  @Autowired BandRepository bandRepository;
  @Autowired UserRepository userRepository;
  @Autowired TestEntityManager em;

  private Long concertId;
  private Long authorId;
  private Long bandA;
  private Long bandB;

  @BeforeEach
  void saveBase() {
    authorId = userRepository.saveAndFlush(User.signUp()).getId();
    bandA = bandRepository.saveAndFlush(BandFixture.band()).getId();
    bandB = bandRepository.saveAndFlush(BandFixture.band()).getId();
    Concert concert = concertRepository.saveAndFlush(ConcertFixture.concert(bandA));
    concertId = concert.getId();
  }

  private FeedPost feed(Set<Long> bandIds, List<FeedAttachment> attachments, List<FeedLink> links) {
    return FeedPost.builder()
        .concertId(concertId)
        .authorUserId(authorId)
        .notice(false)
        .visibility(FeedVisibility.TEAM)
        .title("리허설 장소 공지")
        .body("이번 주 토요일 리허설은 합주실에서 합니다.")
        .bandIds(bandIds)
        .attachments(attachments)
        .links(links)
        .build();
  }

  private FeedPost save(
      Long concertId, boolean notice, FeedVisibility visibility, Set<Long> bandIds) {
    return feedPostRepository.saveAndFlush(
        FeedPost.builder()
            .concertId(concertId)
            .authorUserId(authorId)
            .notice(notice)
            .visibility(visibility)
            .title("제목")
            .body("본문")
            .bandIds(bandIds)
            .attachments(List.of())
            .links(List.of())
            .build());
  }

  private static PageRequest latest(int page, int size) {
    return PageRequest.of(
        page,
        size,
        Sort.by(Sort.Direction.DESC, "createdAt").and(Sort.by(Sort.Direction.DESC, "id")));
  }

  @Test
  @DisplayName("findVisible: 전체 공개 글과 내 밴드가 공개 대상인 TEAM 글만, 다른 팀 TEAM 글·다른 공연 글·공지는 뺀다")
  void findVisibleScopeAll() {
    Long otherBand = bandRepository.saveAndFlush(BandFixture.band()).getId();
    Long otherConcert = concertRepository.saveAndFlush(ConcertFixture.concert(bandA)).getId();
    FeedPost all = save(concertId, false, FeedVisibility.ALL, Set.of(otherBand));
    FeedPost mineTeam = save(concertId, false, FeedVisibility.TEAM, Set.of(bandA));
    save(concertId, false, FeedVisibility.TEAM, Set.of(otherBand)); // 다른 팀 TEAM 글
    save(otherConcert, false, FeedVisibility.ALL, Set.of(bandA)); // 다른 공연
    save(concertId, true, FeedVisibility.ALL, Set.of(bandA)); // 공지

    Page<FeedPost> page =
        feedPostRepository.findVisible(concertId, false, Set.of(bandA), false, latest(0, 10));

    assertThat(page.getContent())
        .extracting(FeedPost::getId)
        .containsExactly(mineTeam.getId(), all.getId());
    assertThat(page.getTotalElements()).isEqualTo(2);
  }

  @Test
  @DisplayName("findVisible: scope TEAM은 내 밴드가 bandIds에 있는 글만(전체 공개 글이어도 우리 팀이 쓴 글이면 포함)")
  void findVisibleScopeTeam() {
    Long otherBand = bandRepository.saveAndFlush(BandFixture.band()).getId();
    FeedPost mineAll = save(concertId, false, FeedVisibility.ALL, Set.of(bandA));
    FeedPost mineTeam = save(concertId, false, FeedVisibility.TEAM, Set.of(bandA, otherBand));
    save(concertId, false, FeedVisibility.ALL, Set.of(otherBand)); // 다른 팀이 쓴 전체 공개 글

    Page<FeedPost> page =
        feedPostRepository.findVisible(concertId, false, Set.of(bandA), true, latest(0, 10));

    assertThat(page.getContent())
        .extracting(FeedPost::getId)
        .containsExactly(mineTeam.getId(), mineAll.getId());
  }

  @Test
  @DisplayName("findVisible: 글이 두 밴드를 다 가져도, 내가 두 밴드에 모두 속해도 한 번만 나온다")
  void findVisibleNoDuplicateRows() {
    FeedPost both = save(concertId, false, FeedVisibility.TEAM, Set.of(bandA, bandB));

    Page<FeedPost> page =
        feedPostRepository.findVisible(
            concertId, false, Set.of(bandA, bandB), false, latest(0, 10));

    assertThat(page.getContent()).extracting(FeedPost::getId).containsExactly(both.getId());
    assertThat(page.getTotalElements()).isEqualTo(1);
  }

  @Test
  @DisplayName("findVisible: notice=true면 공지만 나온다")
  void findVisibleNotices() {
    save(concertId, false, FeedVisibility.ALL, Set.of(bandA));
    FeedPost notice = save(concertId, true, FeedVisibility.ALL, Set.of(bandA));

    Page<FeedPost> page =
        feedPostRepository.findVisible(concertId, true, Set.of(bandA), false, latest(0, 10));

    assertThat(page.getContent()).extracting(FeedPost::getId).containsExactly(notice.getId());
  }

  @Test
  @DisplayName("findVisible: 같은 시각의 글도 id 보조 정렬로 페이지 경계에서 중복·누락 없이 나뉜다")
  void findVisiblePagesStablyWithSameCreatedAt() {
    for (int i = 0; i < 5; i++) {
      save(concertId, false, FeedVisibility.ALL, Set.of(bandA));
    }
    em.getEntityManager()
        .createNativeQuery("update feed_posts set created_at = '2026-11-11 10:00:00'")
        .executeUpdate();
    em.clear();

    List<Long> seen = new ArrayList<>();
    for (int page = 0; page < 3; page++) {
      feedPostRepository
          .findVisible(concertId, false, Set.of(bandA), false, latest(page, 2))
          .forEach(p -> seen.add(p.getId()));
    }

    assertThat(seen).hasSize(5).doesNotHaveDuplicates();
    assertThat(seen).isSortedAccordingTo(Comparator.reverseOrder());
  }

  @Test
  @DisplayName("findBandRows·findImageRows: 글 id별 밴드와 사진을 한 번에 읽고, 사진은 sortOrder 순이다")
  void findsBandAndImageRowsInBatch() {
    FeedPost first =
        feedPostRepository.saveAndFlush(
            FeedPost.builder()
                .concertId(concertId)
                .authorUserId(authorId)
                .notice(false)
                .visibility(FeedVisibility.TEAM)
                .title("제목")
                .body("본문")
                .bandIds(Set.of(bandA, bandB))
                .attachments(
                    List.of(
                        FeedAttachment.image("feed/b.jpg", 1),
                        FeedAttachment.image("feed/a.jpg", 0),
                        FeedAttachment.file("feed/doc.pdf", "문서.pdf", 2)))
                .links(List.of())
                .build());
    FeedPost second = save(concertId, false, FeedVisibility.ALL, Set.of(bandA));
    em.clear();

    List<FeedPostRepository.PostBand> bands =
        feedPostRepository.findBandRows(List.of(first.getId(), second.getId()));
    List<FeedPostRepository.PostImage> images =
        feedPostRepository.findImageRows(List.of(first.getId(), second.getId()));

    assertThat(bands).hasSize(3);
    assertThat(images)
        .extracting(FeedPostRepository.PostImage::getFileKey)
        .containsExactly("feed/a.jpg", "feed/b.jpg");
  }

  private FeedPost saveAndReload(FeedPost feed) {
    Long id = feedPostRepository.saveAndFlush(feed).getId();
    em.clear();
    return feedPostRepository.findById(id).orElseThrow();
  }

  private long count(String table, Long postId) {
    return ((Number)
            em.getEntityManager()
                .createNativeQuery("select count(*) from " + table + " where post_id = ?1")
                .setParameter(1, postId)
                .getSingleResult())
        .longValue();
  }

  @Test
  @DisplayName("저장하면 밴드·링크·첨부를 함께 읽고, 링크·첨부는 저장한 순서대로 나온다")
  void savesChildrenInOrder() {
    FeedPost loaded =
        saveAndReload(
            feed(
                Set.of(bandA, bandB),
                List.of(
                    FeedAttachment.image("feed/1.jpg", 0),
                    FeedAttachment.image("feed/2.jpg", 1),
                    FeedAttachment.file("feed/setlist.pdf", "셋리스트.pdf", 2)),
                List.of(FeedLink.of("https://a.example", 0), FeedLink.of("https://b.example", 1))));

    assertThat(loaded.getBandIds()).containsExactlyInAnyOrder(bandA, bandB);
    assertThat(loaded.getAttachments())
        .extracting(FeedAttachment::getFileKey)
        .containsExactly("feed/1.jpg", "feed/2.jpg", "feed/setlist.pdf");
    assertThat(loaded.getAttachments().get(2).getFileName()).isEqualTo("셋리스트.pdf");
    assertThat(loaded.getAttachments().get(0).getFileName()).isNull();
    assertThat(loaded.getLinks())
        .extracting(FeedLink::getUrl)
        .containsExactly("https://a.example", "https://b.example");
    assertThat(loaded.getCreatedAt()).isNotNull();
  }

  @Test
  @DisplayName("update는 밴드·링크·첨부를 줄이고 순서를 바꿔 전체 교체하며, 빠진 행은 DB에서 사라진다")
  void updateReplacesChildrenInOrder() {
    FeedPost saved =
        feedPostRepository.saveAndFlush(
            feed(
                Set.of(bandA, bandB),
                List.of(
                    FeedAttachment.image("feed/1.jpg", 0),
                    FeedAttachment.image("feed/2.jpg", 1),
                    FeedAttachment.file("feed/setlist.pdf", "셋리스트.pdf", 2)),
                List.of(FeedLink.of("https://a.example", 0), FeedLink.of("https://b.example", 1))));
    Long id = saved.getId();
    em.clear();

    FeedPost found = feedPostRepository.findById(id).orElseThrow();
    found.update(
        true,
        FeedVisibility.ALL,
        "수정한 제목",
        "수정한 본문",
        Set.of(bandB),
        List.of(FeedAttachment.image("feed/2.jpg", 0)),
        List.of(FeedLink.of("https://b.example", 0)));
    em.flush();
    em.clear();

    FeedPost updated = feedPostRepository.findById(id).orElseThrow();
    assertThat(updated.isNotice()).isTrue();
    assertThat(updated.getVisibility()).isEqualTo(FeedVisibility.ALL);
    assertThat(updated.getTitle()).isEqualTo("수정한 제목");
    assertThat(updated.getBandIds()).containsExactly(bandB);
    assertThat(updated.getAttachments())
        .extracting(FeedAttachment::getFileKey)
        .containsExactly("feed/2.jpg");
    assertThat(updated.getLinks())
        .extracting(FeedLink::getUrl)
        .containsExactly("https://b.example");
    assertThat(count("feed_post_bands", id)).isEqualTo(1);
    assertThat(count("feed_attachments", id)).isEqualTo(1);
    assertThat(count("feed_post_links", id)).isEqualTo(1);
  }

  @Test
  @DisplayName("링크·첨부는 저장된 id 순서가 아니라 sortOrder 오름차순으로 읽힌다")
  void ordersBySortOrderNotId() {
    FeedPost loaded =
        saveAndReload(
            feed(
                Set.of(bandA),
                List.of(
                    FeedAttachment.image("feed/2.jpg", 2),
                    FeedAttachment.image("feed/1.jpg", 1),
                    FeedAttachment.image("feed/0.jpg", 0)),
                List.of(
                    FeedLink.of("https://c.example", 2),
                    FeedLink.of("https://b.example", 1),
                    FeedLink.of("https://a.example", 0))));

    assertThat(loaded.getAttachments())
        .extracting(FeedAttachment::getFileKey)
        .containsExactly("feed/0.jpg", "feed/1.jpg", "feed/2.jpg");
    assertThat(loaded.getLinks())
        .extracting(FeedLink::getUrl)
        .containsExactly("https://a.example", "https://b.example", "https://c.example");
  }

  @Test
  @DisplayName("update로 순서를 뒤집어 교체해도 sortOrder 순서로 읽힌다")
  void updateReordersBySortOrder() {
    Long id =
        feedPostRepository
            .saveAndFlush(
                feed(
                    Set.of(bandA),
                    List.of(FeedAttachment.image("feed/1.jpg", 0)),
                    List.of(FeedLink.of("https://a.example", 0))))
            .getId();
    em.clear();

    FeedPost found = feedPostRepository.findById(id).orElseThrow();
    found.update(
        false,
        FeedVisibility.TEAM,
        "리허설 장소 공지",
        "이번 주 토요일 리허설은 합주실에서 합니다.",
        Set.of(bandA),
        List.of(FeedAttachment.image("feed/2.jpg", 1), FeedAttachment.image("feed/1.jpg", 0)),
        List.of(FeedLink.of("https://b.example", 1), FeedLink.of("https://a.example", 0)));
    em.flush();
    em.clear();

    FeedPost updated = feedPostRepository.findById(id).orElseThrow();
    assertThat(updated.getAttachments())
        .extracting(FeedAttachment::getFileKey)
        .containsExactly("feed/1.jpg", "feed/2.jpg");
    assertThat(updated.getLinks())
        .extracting(FeedLink::getUrl)
        .containsExactly("https://a.example", "https://b.example");
  }

  @Test
  @DisplayName("본문은 그대로 두고 밴드·링크·첨부만 바꿔도 updated_at이 갱신된다")
  void updateTouchesUpdatedAtWhenOnlyChildrenChange() throws InterruptedException {
    Long id =
        feedPostRepository
            .saveAndFlush(
                feed(
                    Set.of(bandA),
                    List.of(FeedAttachment.image("feed/1.jpg", 0)),
                    List.of(FeedLink.of("https://a.example", 0))))
            .getId();
    em.clear();
    final LocalDateTime before = feedPostRepository.findById(id).orElseThrow().getUpdatedAt();
    em.clear();
    Thread.sleep(20);

    FeedPost found = feedPostRepository.findById(id).orElseThrow();
    found.update(
        false,
        FeedVisibility.TEAM,
        "리허설 장소 공지",
        "이번 주 토요일 리허설은 합주실에서 합니다.",
        Set.of(bandB),
        List.of(FeedAttachment.image("feed/2.jpg", 0)),
        List.of(FeedLink.of("https://b.example", 0)));
    em.flush();
    em.clear();

    LocalDateTime after = feedPostRepository.findById(id).orElseThrow().getUpdatedAt();
    assertThat(after).isAfter(before);
  }

  @Test
  @DisplayName("글을 지우면 딸린 밴드·링크·첨부 행도 모두 지워진다")
  void deleteRemovesChildRows() {
    FeedPost saved =
        feedPostRepository.saveAndFlush(
            feed(
                Set.of(bandA),
                List.of(FeedAttachment.image("feed/1.jpg", 0)),
                List.of(FeedLink.of("https://a.example", 0))));
    Long id = saved.getId();
    em.clear();

    feedPostRepository.delete(feedPostRepository.findById(id).orElseThrow());
    em.flush();

    assertThat(feedPostRepository.findById(id)).isEmpty();
    assertThat(count("feed_post_bands", id)).isZero();
    assertThat(count("feed_attachments", id)).isZero();
    assertThat(count("feed_post_links", id)).isZero();
  }

  @Test
  @DisplayName("딸린 테이블의 post_id FK는 ON DELETE CASCADE이고, 공연별 최신순 인덱스가 있다")
  void schemaHasCascadeAndIndex() {
    @SuppressWarnings("unchecked")
    List<Object[]> rules =
        em.getEntityManager()
            .createNativeQuery(
                "select constraint_name, delete_rule"
                    + " from information_schema.referential_constraints"
                    + " where constraint_schema = database()"
                    + " and constraint_name in ('fk_feed_post_bands_post',"
                    + " 'fk_feed_post_links_post', 'fk_feed_attachments_post')")
            .getResultList();
    Map<String, String> deleteRuleByName = new HashMap<>();
    rules.forEach(row -> deleteRuleByName.put(String.valueOf(row[0]), String.valueOf(row[1])));
    assertThat(deleteRuleByName)
        .containsEntry("fk_feed_post_bands_post", "CASCADE")
        .containsEntry("fk_feed_post_links_post", "CASCADE")
        .containsEntry("fk_feed_attachments_post", "CASCADE");

    Number indexedColumns =
        (Number)
            em.getEntityManager()
                .createNativeQuery(
                    "select count(*) from information_schema.statistics"
                        + " where table_schema = database() and table_name = 'feed_posts'"
                        + " and index_name = 'idx_feed_posts_concert_created'")
                .getSingleResult();
    assertThat(indexedColumns.intValue()).isEqualTo(2);
  }
}
