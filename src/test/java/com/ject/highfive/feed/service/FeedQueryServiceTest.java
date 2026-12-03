package com.ject.highfive.feed.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.BDDMockito.given;

import com.ject.highfive.band.entity.Band;
import com.ject.highfive.band.repository.BandRepository;
import com.ject.highfive.concert.exception.ConcertErrorCode;
import com.ject.highfive.concert.repository.ConcertRepository;
import com.ject.highfive.concert.service.TempPermissionChecker;
import com.ject.highfive.feed.dto.FeedDetailResponse;
import com.ject.highfive.feed.entity.FeedAttachment;
import com.ject.highfive.feed.entity.FeedLink;
import com.ject.highfive.feed.entity.FeedPost;
import com.ject.highfive.feed.entity.FeedVisibility;
import com.ject.highfive.feed.repository.FeedCommentRepository;
import com.ject.highfive.feed.repository.FeedPostRepository;
import com.ject.highfive.feed.repository.FeedReactionRepository;
import com.ject.highfive.global.exception.AuthErrorCode;
import com.ject.highfive.global.exception.BusinessException;
import com.ject.highfive.support.BandFixture;
import com.ject.highfive.user.entity.User;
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
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

@ExtendWith(MockitoExtension.class)
class FeedQueryServiceTest {

  static final Long CONCERT_ID = 12L;
  static final Long FEED_ID = 40L;
  static final Long ME = 7L;

  @Mock FeedAccessChecker accessChecker;
  @Mock ConcertRepository concertRepository;
  @Mock TempPermissionChecker tempPermissionChecker;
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
            tempPermissionChecker,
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
}
