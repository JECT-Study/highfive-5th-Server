package com.ject.highfive.feed.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import com.ject.highfive.band.entity.Band;
import com.ject.highfive.band.repository.BandRepository;
import com.ject.highfive.concert.exception.ConcertErrorCode;
import com.ject.highfive.concert.repository.ConcertRepository;
import com.ject.highfive.concert.service.ConcertPermissionChecker;
import com.ject.highfive.feed.dto.FeedDetailResponse;
import com.ject.highfive.feed.dto.FeedListItemResponse;
import com.ject.highfive.feed.dto.FeedNoticeItemResponse;
import com.ject.highfive.feed.entity.FeedAttachment;
import com.ject.highfive.feed.entity.FeedLink;
import com.ject.highfive.feed.entity.FeedPost;
import com.ject.highfive.feed.entity.FeedScope;
import com.ject.highfive.feed.entity.FeedSort;
import com.ject.highfive.feed.entity.FeedVisibility;
import com.ject.highfive.feed.repository.FeedCommentRepository;
import com.ject.highfive.feed.repository.FeedPostRepository;
import com.ject.highfive.feed.repository.FeedReactionRepository;
import com.ject.highfive.feed.repository.PostCount;
import com.ject.highfive.global.common.response.PageResponse;
import com.ject.highfive.global.exception.AuthErrorCode;
import com.ject.highfive.global.exception.BusinessException;
import com.ject.highfive.support.BandFixture;
import com.ject.highfive.support.ConcertFixture;
import com.ject.highfive.user.entity.User;
import com.ject.highfive.user.entity.UserStatus;
import com.ject.highfive.user.repository.UserRepository;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.assertj.core.groups.Tuple;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.test.util.ReflectionTestUtils;

@ExtendWith(MockitoExtension.class)
class FeedQueryServiceTest {

  static final Long CONCERT_ID = 12L;
  static final Long FEED_ID = 40L;
  static final Long ME = 7L;

  @Mock FeedAccessChecker accessChecker;
  @Mock ConcertRepository concertRepository;
  @Mock ConcertPermissionChecker concertPermissionChecker;
  @Mock FeedPostRepository feedPostRepository;
  @Mock FeedCommentRepository commentRepository;
  @Mock FeedReactionRepository reactionRepository;
  @Mock UserRepository userRepository;
  @Mock BandRepository bandRepository;

  FeedQueryService service;

  @BeforeEach
  void setUp() {
    service =
        new FeedQueryService(
            accessChecker,
            concertRepository,
            concertPermissionChecker,
            feedPostRepository,
            commentRepository,
            reactionRepository,
            userRepository,
            bandRepository,
            new FeedFileUrlResolver("https://cdn.example.com/dev"));
  }

  static User user(Long id, String nickname) {
    User user = User.signUp();
    ReflectionTestUtils.setField(user, "id", id);
    user.updateProfile(nickname, null);
    return user;
  }

  static Band band(Long id, String name) {
    Band band = BandFixture.band();
    ReflectionTestUtils.setField(band, "id", id);
    ReflectionTestUtils.setField(band, "name", name);
    return band;
  }

  static FeedPost post(
      Long id, Long authorId, boolean notice, FeedVisibility visibility, Set<Long> bandIds) {
    FeedPost post =
        FeedPost.builder()
            .concertId(CONCERT_ID)
            .authorUserId(authorId)
            .notice(notice)
            .visibility(visibility)
            .title("제목 " + id)
            .body("본문 " + id)
            .bandIds(bandIds)
            .attachments(
                List.of(
                    // DB에서 읽으면 @OrderBy로 sortOrder 순이다. 메모리에서는 정렬된 채로 만든다
                    FeedAttachment.image("feed/a.jpg", 0),
                    FeedAttachment.image("feed/b.jpg", 1),
                    FeedAttachment.file("feed/setlist.pdf", "셋리스트.pdf", 2)))
            .links(List.of(FeedLink.of("https://link/1", 0), FeedLink.of("https://link/2", 1)))
            .build();
    ReflectionTestUtils.setField(post, "id", id);
    ReflectionTestUtils.setField(post, "createdAt", LocalDateTime.of(2026, 11, 11, 10, 20));
    ReflectionTestUtils.setField(post, "updatedAt", LocalDateTime.of(2026, 11, 11, 10, 20));
    return post;
  }

  // ---- 상세 ----

  @Test
  @DisplayName("상세: 사진·파일·링크를 순서대로 URL로 바꾸고 작성자·밴드·반응·isMine을 채운다")
  void detailMapsEverything() {
    FeedPost feed = post(FEED_ID, ME, true, FeedVisibility.ALL, Set.of(3L));
    given(accessChecker.loadReadable(FEED_ID, ME)).willReturn(feed);
    given(userRepository.findById(ME)).willReturn(Optional.of(user(ME, "기타리스트")));
    given(bandRepository.findAllById(Set.of(3L))).willReturn(List.of(band(3L, "새벽세시")));
    given(reactionRepository.countByIdPostId(FEED_ID)).willReturn(5L);
    given(reactionRepository.existsByIdPostIdAndIdUserId(FEED_ID, ME)).willReturn(true);

    FeedDetailResponse response = service.detail(FEED_ID, ME);

    assertThat(response.feedId()).isEqualTo(FEED_ID);
    assertThat(response.isNotice()).isTrue();
    assertThat(response.images())
        .extracting(i -> i.fileKey(), i -> i.url())
        .containsExactly(
            Tuple.tuple("feed/a.jpg", "https://cdn.example.com/dev/feed/a.jpg"),
            Tuple.tuple("feed/b.jpg", "https://cdn.example.com/dev/feed/b.jpg"));
    assertThat(response.attachments()).hasSize(1);
    assertThat(response.attachments().get(0).fileName()).isEqualTo("셋리스트.pdf");
    assertThat(response.attachments().get(0).url())
        .isEqualTo("https://cdn.example.com/dev/feed/setlist.pdf");
    assertThat(response.attachments().get(0).sizeBytes()).isNull();
    assertThat(response.linkUrls()).containsExactly("https://link/1", "https://link/2");
    assertThat(response.author().nickname()).isEqualTo("기타리스트");
    assertThat(response.bands()).extracting(b -> b.bandName()).containsExactly("새벽세시");
    assertThat(response.reactionCount()).isEqualTo(5L);
    assertThat(response.isReacted()).isTrue();
    assertThat(response.isMine()).isTrue();
  }

  @Test
  @DisplayName("상세: 수정한 적이 없으면 updatedAt은 null, 수정했으면 값이 나온다")
  void detailUpdatedAt() {
    FeedPost untouched = post(FEED_ID, ME, false, FeedVisibility.ALL, Set.of(3L));
    given(accessChecker.loadReadable(FEED_ID, ME)).willReturn(untouched);
    given(userRepository.findById(ME)).willReturn(Optional.of(user(ME, "기타리스트")));
    given(bandRepository.findAllById(Set.of(3L))).willReturn(List.of(band(3L, "새벽세시")));

    assertThat(service.detail(FEED_ID, ME).updatedAt()).isNull();

    ReflectionTestUtils.setField(untouched, "updatedAt", LocalDateTime.of(2026, 11, 12, 9, 0));
    assertThat(service.detail(FEED_ID, ME).updatedAt())
        .isEqualTo(LocalDateTime.of(2026, 11, 12, 9, 0));
  }

  @Test
  @DisplayName("상세: 남의 글이면 isMine이 false")
  void detailNotMine() {
    FeedPost feed = post(FEED_ID, 8L, false, FeedVisibility.ALL, Set.of(3L));
    given(accessChecker.loadReadable(FEED_ID, ME)).willReturn(feed);
    given(userRepository.findById(8L)).willReturn(Optional.of(user(8L, "드러머")));
    given(bandRepository.findAllById(Set.of(3L))).willReturn(List.of(band(3L, "새벽세시")));

    assertThat(service.detail(FEED_ID, ME).isMine()).isFalse();
  }

  @Test
  @DisplayName("상세: 글이 없으면 접근 검사의 404를 그대로 던진다")
  void detailFeedMissing() {
    given(accessChecker.loadReadable(FEED_ID, ME))
        .willThrow(new BusinessException(ConcertErrorCode.FEED_NOT_FOUND));

    assertThatThrownBy(() -> service.detail(FEED_ID, ME))
        .isInstanceOfSatisfying(
            BusinessException.class,
            e -> assertThat(e.getErrorCode()).isEqualTo(ConcertErrorCode.FEED_NOT_FOUND));
  }

  @Test
  @DisplayName("상세: 공개 대상이 아니면 접근 검사의 403을 그대로 던진다")
  void detailForbidden() {
    given(accessChecker.loadReadable(FEED_ID, ME))
        .willThrow(new BusinessException(AuthErrorCode.FORBIDDEN));

    assertThatThrownBy(() -> service.detail(FEED_ID, ME))
        .isInstanceOfSatisfying(
            BusinessException.class,
            e -> assertThat(e.getErrorCode()).isEqualTo(AuthErrorCode.FORBIDDEN));
  }

  // ---- 목록·공지 공통 준비 ----

  private void givenConcertAndMyBands(Set<Long> myBandIds) {
    given(concertRepository.findWithoutLockByIdAndDeletedAtIsNull(CONCERT_ID))
        .willReturn(Optional.of(ConcertFixture.concert()));
    given(concertPermissionChecker.checkParticipant(CONCERT_ID, ME)).willReturn(myBandIds);
  }

  private FeedPostRepository.PostBand postBand(Long postId, Long bandId) {
    return new FeedPostRepository.PostBand() {
      @Override
      public Long getPostId() {
        return postId;
      }

      @Override
      public Long getBandId() {
        return bandId;
      }
    };
  }

  private FeedPostRepository.PostImage postImage(Long postId, String fileKey) {
    return new FeedPostRepository.PostImage() {
      @Override
      public Long getPostId() {
        return postId;
      }

      @Override
      public String getFileKey() {
        return fileKey;
      }
    };
  }

  private PostCount postCount(Long postId, long count) {
    return new PostCount() {
      @Override
      public Long getPostId() {
        return postId;
      }

      @Override
      public Long getCount() {
        return count;
      }
    };
  }

  // ---- 목록 ----

  @Test
  @DisplayName("목록: 공지를 뺀 쿼리를 최신순(createdAt, id 내림차순)·0부터 센 페이지로 부르고 카드를 채운다")
  void listBuildsCards() {
    givenConcertAndMyBands(Set.of(3L));
    FeedPost mine = post(40L, ME, false, FeedVisibility.ALL, Set.of(3L));
    FeedPost others = post(41L, 8L, false, FeedVisibility.TEAM, Set.of(3L, 4L));
    given(
            feedPostRepository.findVisible(
                eq(CONCERT_ID), eq(false), eq(Set.of(3L)), eq(false), any(Pageable.class)))
        .willReturn(new PageImpl<>(List.of(mine, others), PageRequest.of(1, 2), 5));
    given(userRepository.findAllById(any()))
        .willReturn(List.of(user(ME, "기타리스트"), user(8L, "드러머")));
    given(feedPostRepository.findBandRows(any()))
        .willReturn(List.of(postBand(40L, 3L), postBand(41L, 4L), postBand(41L, 3L)));
    given(bandRepository.findAllById(any())).willReturn(List.of(band(4L, "한밤"), band(3L, "새벽세시")));
    given(feedPostRepository.findImageRows(any()))
        .willReturn(List.of(postImage(40L, "feed/a.jpg"), postImage(40L, "feed/b.jpg")));
    given(commentRepository.countByPostIds(any())).willReturn(List.of(postCount(40L, 3)));
    given(reactionRepository.countByPostIds(any()))
        .willReturn(List.of(postCount(40L, 5), postCount(41L, 1)));
    given(reactionRepository.findReactedPostIds(any(), eq(ME))).willReturn(List.of(40L));

    PageResponse<FeedListItemResponse> response =
        service.list(CONCERT_ID, ME, FeedScope.ALL, FeedSort.LATEST, 2, 2);

    ArgumentCaptor<Pageable> pageable = ArgumentCaptor.forClass(Pageable.class);
    verify(feedPostRepository)
        .findVisible(eq(CONCERT_ID), eq(false), eq(Set.of(3L)), eq(false), pageable.capture());
    assertThat(pageable.getValue().getPageNumber()).isEqualTo(1);
    assertThat(pageable.getValue().getPageSize()).isEqualTo(2);
    assertThat(pageable.getValue().getSort().getOrderFor("createdAt").isDescending()).isTrue();
    assertThat(pageable.getValue().getSort().getOrderFor("id").isDescending()).isTrue();
    assertThat(response.page()).isEqualTo(2);
    assertThat(response.totalElements()).isEqualTo(5);

    FeedListItemResponse first = response.content().get(0);
    assertThat(first.feedId()).isEqualTo(40L);
    assertThat(first.thumbnailUrl()).isEqualTo("https://cdn.example.com/dev/feed/a.jpg");
    assertThat(first.author().nickname()).isEqualTo("기타리스트");
    assertThat(first.bands()).extracting(b -> b.bandName()).containsExactly("새벽세시");
    assertThat(first.commentCount()).isEqualTo(3);
    assertThat(first.reactionCount()).isEqualTo(5);
    assertThat(first.isReacted()).isTrue();
    assertThat(first.isMine()).isTrue();

    FeedListItemResponse second = response.content().get(1);
    assertThat(second.thumbnailUrl()).isNull();
    assertThat(second.bands()).extracting(b -> b.bandId()).containsExactly(3L, 4L);
    assertThat(second.commentCount()).isZero();
    assertThat(second.reactionCount()).isEqualTo(1);
    assertThat(second.isReacted()).isFalse();
    assertThat(second.isMine()).isFalse();
  }

  @Test
  @DisplayName("목록: sort=OLDEST는 오래된순(createdAt, id 오름차순), scope=TEAM은 teamOnly=true로 부른다")
  void listPassesSortAndScope() {
    givenConcertAndMyBands(Set.of(3L));
    given(
            feedPostRepository.findVisible(
                eq(CONCERT_ID), eq(false), eq(Set.of(3L)), eq(true), any(Pageable.class)))
        .willReturn(new PageImpl<>(List.of(), PageRequest.of(0, 10), 0));

    service.list(CONCERT_ID, ME, FeedScope.TEAM, FeedSort.OLDEST, 1, 10);

    ArgumentCaptor<Pageable> pageable = ArgumentCaptor.forClass(Pageable.class);
    verify(feedPostRepository)
        .findVisible(eq(CONCERT_ID), eq(false), eq(Set.of(3L)), eq(true), pageable.capture());
    assertThat(pageable.getValue().getSort().getOrderFor("createdAt").isAscending()).isTrue();
    assertThat(pageable.getValue().getSort().getOrderFor("id").isAscending()).isTrue();
  }

  @Test
  @DisplayName("목록: 글이 없으면 일괄 조회를 하지 않는다")
  void listEmptySkipsBatchQueries() {
    givenConcertAndMyBands(Set.of(3L));
    given(feedPostRepository.findVisible(any(), eq(false), any(), eq(false), any(Pageable.class)))
        .willReturn(new PageImpl<>(List.of(), PageRequest.of(0, 10), 0));

    PageResponse<FeedListItemResponse> response =
        service.list(CONCERT_ID, ME, FeedScope.ALL, FeedSort.LATEST, 1, 10);

    assertThat(response.content()).isEmpty();
    verify(userRepository, never()).findAllById(any());
    verify(feedPostRepository, never()).findBandRows(any());
    verify(commentRepository, never()).countByPostIds(any());
  }

  @Test
  @DisplayName("목록: 공연이 없거나 삭제됐으면 404 CONCERT_001이고 권한·글은 보지 않는다")
  void listConcertMissing() {
    given(concertRepository.findWithoutLockByIdAndDeletedAtIsNull(CONCERT_ID))
        .willReturn(Optional.empty());

    assertThatThrownBy(() -> service.list(CONCERT_ID, ME, FeedScope.ALL, FeedSort.LATEST, 1, 10))
        .isInstanceOfSatisfying(
            BusinessException.class,
            e -> assertThat(e.getErrorCode()).isEqualTo(ConcertErrorCode.CONCERT_NOT_FOUND));
    verify(concertPermissionChecker, never()).checkParticipant(any(), any());
  }

  @Test
  @DisplayName("목록: 참여 팀 멤버가 아니면 403이고 글을 읽지 않는다")
  void listNotParticipant() {
    given(concertRepository.findWithoutLockByIdAndDeletedAtIsNull(CONCERT_ID))
        .willReturn(Optional.of(ConcertFixture.concert()));
    given(concertPermissionChecker.checkParticipant(CONCERT_ID, ME))
        .willThrow(new BusinessException(AuthErrorCode.FORBIDDEN));

    assertThatThrownBy(() -> service.list(CONCERT_ID, ME, FeedScope.ALL, FeedSort.LATEST, 1, 10))
        .isInstanceOf(BusinessException.class);
    verify(feedPostRepository, never())
        .findVisible(any(), anyBoolean(), any(), anyBoolean(), any());
  }

  @Test
  @DisplayName("목록: 탈퇴한 작성자는 '탈퇴한 사용자'로 나온다")
  void listShowsWithdrawnAuthor() {
    givenConcertAndMyBands(Set.of(3L));
    FeedPost withdrawnPost = post(40L, 8L, false, FeedVisibility.ALL, Set.of(3L));
    given(feedPostRepository.findVisible(any(), eq(false), any(), eq(false), any(Pageable.class)))
        .willReturn(new PageImpl<>(List.of(withdrawnPost), PageRequest.of(0, 10), 1));
    User withdrawn = user(8L, "탈퇴자닉네임");
    ReflectionTestUtils.setField(withdrawn, "status", UserStatus.WITHDRAWN);
    given(userRepository.findAllById(any())).willReturn(List.of(withdrawn));
    given(feedPostRepository.findBandRows(any())).willReturn(List.of(postBand(40L, 3L)));
    given(bandRepository.findAllById(any())).willReturn(List.of(band(3L, "새벽세시")));
    given(feedPostRepository.findImageRows(any())).willReturn(List.of());
    given(commentRepository.countByPostIds(any())).willReturn(List.of());
    given(reactionRepository.countByPostIds(any())).willReturn(List.of());
    given(reactionRepository.findReactedPostIds(any(), eq(ME))).willReturn(List.of());

    PageResponse<FeedListItemResponse> response =
        service.list(CONCERT_ID, ME, FeedScope.ALL, FeedSort.LATEST, 1, 10);

    assertThat(response.content().get(0).author().nickname()).isEqualTo("탈퇴한 사용자");
  }

  // ---- 공지 ----

  @Test
  @DisplayName("공지: 공지만 최신순으로 읽고 제목·작성자·밴드·시각만 채운다")
  void listNoticesBuildsCards() {
    givenConcertAndMyBands(Set.of(3L));
    FeedPost notice = post(40L, ME, true, FeedVisibility.ALL, Set.of(3L));
    given(
            feedPostRepository.findVisible(
                eq(CONCERT_ID), eq(true), eq(Set.of(3L)), eq(false), any(Pageable.class)))
        .willReturn(new PageImpl<>(List.of(notice), PageRequest.of(0, 2), 3));
    given(userRepository.findAllById(any())).willReturn(List.of(user(ME, "기타리스트")));
    given(feedPostRepository.findBandRows(any())).willReturn(List.of(postBand(40L, 3L)));
    given(bandRepository.findAllById(any())).willReturn(List.of(band(3L, "새벽세시")));

    PageResponse<FeedNoticeItemResponse> response =
        service.listNotices(CONCERT_ID, ME, FeedScope.ALL, 1, 2);

    ArgumentCaptor<Pageable> pageable = ArgumentCaptor.forClass(Pageable.class);
    verify(feedPostRepository)
        .findVisible(eq(CONCERT_ID), eq(true), eq(Set.of(3L)), eq(false), pageable.capture());
    assertThat(pageable.getValue().getSort().getOrderFor("createdAt").isDescending()).isTrue();
    assertThat(response.size()).isEqualTo(2);
    assertThat(response.totalElements()).isEqualTo(3);
    assertThat(response.hasNext()).isTrue();
    assertThat(response.content().get(0).title()).isEqualTo("제목 40");
    assertThat(response.content().get(0).author().nickname()).isEqualTo("기타리스트");
    assertThat(response.content().get(0).bands())
        .extracting(b -> b.bandName())
        .containsExactly("새벽세시");
    verify(feedPostRepository, never()).findImageRows(any());
    verify(commentRepository, never()).countByPostIds(any());
    verify(reactionRepository, never()).countByPostIds(any());
  }

  @Test
  @DisplayName("공지: 공지가 size 이하면 hasNext가 false")
  void listNoticesNoNextWhenFewer() {
    givenConcertAndMyBands(Set.of(3L));
    FeedPost a = post(40L, ME, true, FeedVisibility.ALL, Set.of(3L));
    FeedPost b = post(41L, ME, true, FeedVisibility.ALL, Set.of(3L));
    given(feedPostRepository.findVisible(any(), eq(true), any(), eq(false), any(Pageable.class)))
        .willReturn(new PageImpl<>(List.of(a, b), PageRequest.of(0, 2), 2));
    given(userRepository.findAllById(any())).willReturn(List.of(user(ME, "기타리스트")));
    given(feedPostRepository.findBandRows(any()))
        .willReturn(List.of(postBand(40L, 3L), postBand(41L, 3L)));
    given(bandRepository.findAllById(any())).willReturn(List.of(band(3L, "새벽세시")));

    PageResponse<FeedNoticeItemResponse> response =
        service.listNotices(CONCERT_ID, ME, FeedScope.ALL, 1, 2);

    assertThat(response.content()).hasSize(2);
    assertThat(response.hasNext()).isFalse();
  }
}
