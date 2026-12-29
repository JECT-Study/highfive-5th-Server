package com.ject.highfive.feed.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.willThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

import com.ject.highfive.concert.exception.ConcertErrorCode;
import com.ject.highfive.concert.repository.ConcertRepository;
import com.ject.highfive.concert.service.ConcertPermissionChecker;
import com.ject.highfive.feed.dto.FeedCreateResponse;
import com.ject.highfive.feed.dto.FeedWriteRequest;
import com.ject.highfive.feed.entity.FeedAttachment;
import com.ject.highfive.feed.entity.FeedLink;
import com.ject.highfive.feed.entity.FeedPost;
import com.ject.highfive.feed.entity.FeedVisibility;
import com.ject.highfive.feed.repository.FeedPostRepository;
import com.ject.highfive.global.exception.AuthErrorCode;
import com.ject.highfive.global.exception.BusinessException;
import com.ject.highfive.moderation.exception.ModerationErrorCode;
import com.ject.highfive.moderation.service.BannedWordChecker;
import com.ject.highfive.support.ConcertFixture;
import com.ject.highfive.support.TestClock;
import java.time.Clock;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.test.util.ReflectionTestUtils;

@ExtendWith(MockitoExtension.class)
class FeedServiceTest {

  private static final Long CONCERT_ID = 12L;
  private static final Long FEED_ID = 40L;
  private static final Long AUTHOR_ID = 7L;
  private static final Long OTHER_USER_ID = 8L;
  private static final Long BAND_A = 3L;
  private static final Long BAND_B = 4L;
  private static final Long STRANGER_BAND = 99L;

  @Mock FeedPostRepository feedPostRepository;
  @Mock ConcertRepository concertRepository;
  @Mock ConcertPermissionChecker concertPermissionChecker;
  @Mock ApplicationEventPublisher eventPublisher;
  @Mock BannedWordChecker bannedWordChecker;
  @Spy Clock clock = TestClock.fixed();
  @InjectMocks FeedService service;

  private FeedWriteRequest request(FeedVisibility visibility, List<Long> bandIds) {
    return new FeedWriteRequest(
        false,
        visibility,
        bandIds,
        "리허설 장소 공지",
        "이번 주 토요일 리허설은 합주실에서 합니다.",
        List.of("feed/1.jpg", "feed/2.jpg"),
        List.of(new FeedWriteRequest.Attachment("feed/setlist.pdf", "셋리스트.pdf")),
        List.of("https://a.example", "https://b.example"));
  }

  private void givenConcertExists(Long concertId) {
    given(concertRepository.findWithoutLockByIdAndDeletedAtIsNull(concertId))
        .willReturn(Optional.of(ConcertFixture.concert()));
  }

  private void givenConcertMissing(Long concertId) {
    given(concertRepository.findWithoutLockByIdAndDeletedAtIsNull(concertId))
        .willReturn(Optional.empty());
  }

  private void givenParticipating(Set<Long> myBandIds) {
    given(concertPermissionChecker.checkParticipant(CONCERT_ID, AUTHOR_ID)).willReturn(myBandIds);
  }

  // 저장소가 id를 붙여 주는 것을 흉내 낸다
  private void givenSaveAssignsId() {
    given(feedPostRepository.save(any(FeedPost.class)))
        .willAnswer(
            invocation -> {
              FeedPost feed = invocation.getArgument(0);
              ReflectionTestUtils.setField(feed, "id", FEED_ID);
              return feed;
            });
  }

  private FeedPost savedFeed() {
    return request(FeedVisibility.TEAM, List.of(BAND_A))
        .toEntity(CONCERT_ID, AUTHOR_ID, Set.of(BAND_A));
  }

  private void givenFeedExists() {
    given(feedPostRepository.findById(FEED_ID)).willReturn(Optional.of(savedFeed()));
  }

  private FeedPost capturedSave() {
    ArgumentCaptor<FeedPost> captor = ArgumentCaptor.forClass(FeedPost.class);
    verify(feedPostRepository).save(captor.capture());
    return captor.getValue();
  }

  // ---- 작성 ----

  @Test
  @DisplayName("작성하면 글을 저장하고 feedId를 돌려준다. 사진이 먼저 번호를 받고 이어서 파일이 받는다")
  void createSavesFeed() {
    givenConcertExists(CONCERT_ID);
    givenParticipating(Set.of(BAND_A, BAND_B));
    givenSaveAssignsId();

    FeedCreateResponse response =
        service.create(CONCERT_ID, AUTHOR_ID, request(FeedVisibility.TEAM, List.of(BAND_A)));

    assertThat(response.feedId()).isEqualTo(FEED_ID);
    FeedPost saved = capturedSave();
    assertThat(saved.getConcertId()).isEqualTo(CONCERT_ID);
    assertThat(saved.getAuthorUserId()).isEqualTo(AUTHOR_ID);
    assertThat(saved.getTitle()).isEqualTo("리허설 장소 공지");
    assertThat(saved.getBandIds()).containsExactly(BAND_A);
    assertThat(saved.getAttachments())
        .extracting(FeedAttachment::getFileKey, FeedAttachment::getSortOrder)
        .containsExactly(
            tuple("feed/1.jpg", 0), tuple("feed/2.jpg", 1), tuple("feed/setlist.pdf", 2));
    assertThat(saved.getLinks())
        .extracting(FeedLink::getUrl, FeedLink::getSortOrder)
        .containsExactly(tuple("https://a.example", 0), tuple("https://b.example", 1));
  }

  @Test
  @DisplayName("작성: 공지면 공개 범위를 담아 공지 알림 이벤트를 내고, 일반 글이면 내지 않는다")
  void noticePublishesEvent() {
    givenConcertExists(CONCERT_ID);
    givenParticipating(Set.of(BAND_A, BAND_B));
    givenSaveAssignsId();
    FeedWriteRequest normal = request(FeedVisibility.TEAM, List.of(BAND_A));
    FeedWriteRequest notice =
        new FeedWriteRequest(
            true,
            FeedVisibility.TEAM,
            List.of(BAND_A),
            normal.title(),
            normal.body(),
            null,
            null,
            null);

    service.create(CONCERT_ID, AUTHOR_ID, normal);
    verify(eventPublisher, never()).publishEvent(any());

    service.create(CONCERT_ID, AUTHOR_ID, notice);
    verify(eventPublisher)
        .publishEvent(
            new FeedNoticePostedEvent(
                CONCERT_ID, FEED_ID, AUTHOR_ID, "리허설 장소 공지", FeedVisibility.TEAM, Set.of(BAND_A)));
  }

  @Test
  @DisplayName("작성: ALL이면 요청의 bandIds는 무시하고 내 참여 밴드 전부를 저장한다")
  void allIgnoresRequestBandIds() {
    givenConcertExists(CONCERT_ID);
    givenParticipating(Set.of(BAND_A, BAND_B));
    givenSaveAssignsId();

    service.create(CONCERT_ID, AUTHOR_ID, request(FeedVisibility.ALL, List.of(STRANGER_BAND)));

    assertThat(capturedSave().getBandIds()).containsExactlyInAnyOrder(BAND_A, BAND_B);
  }

  @Test
  @DisplayName("작성: TEAM에 같은 밴드 id를 두 번 보내도 한 번만 저장한다")
  void teamDeduplicatesBandIds() {
    givenConcertExists(CONCERT_ID);
    givenParticipating(Set.of(BAND_A, BAND_B));
    givenSaveAssignsId();

    service.create(CONCERT_ID, AUTHOR_ID, request(FeedVisibility.TEAM, List.of(BAND_A, BAND_A)));

    assertThat(capturedSave().getBandIds()).containsExactly(BAND_A);
  }

  @Test
  @DisplayName("작성: 선택 목록을 보내지 않으면(null) 빈 목록으로 저장한다")
  void omittedOptionalListsAreEmpty() {
    givenConcertExists(CONCERT_ID);
    givenParticipating(Set.of(BAND_A));
    givenSaveAssignsId();
    FeedWriteRequest minimal =
        new FeedWriteRequest(true, FeedVisibility.ALL, null, "제목", "본문", null, null, null);

    service.create(CONCERT_ID, AUTHOR_ID, minimal);

    FeedPost saved = capturedSave();
    assertThat(saved.isNotice()).isTrue();
    assertThat(saved.getAttachments()).isEmpty();
    assertThat(saved.getLinks()).isEmpty();
  }

  @Test
  @DisplayName("작성: 공연이 없으면 404 CONCERT_001이고 멤버 확인으로 넘어가지 않는다")
  void createConcertNotFoundComesBeforeForbidden() {
    givenConcertMissing(CONCERT_ID);

    assertThatThrownBy(
            () -> service.create(CONCERT_ID, AUTHOR_ID, request(FeedVisibility.ALL, null)))
        .isInstanceOf(BusinessException.class)
        .extracting(e -> ((BusinessException) e).getErrorCode())
        .isEqualTo(ConcertErrorCode.CONCERT_NOT_FOUND);
    verifyNoInteractions(concertPermissionChecker);
  }

  @Test
  @DisplayName("작성: 참여 팀 멤버가 아니면 403 AUTH_005이고 저장하지 않는다")
  void createByNonMemberIsForbidden() {
    givenConcertExists(CONCERT_ID);
    willThrow(new BusinessException(AuthErrorCode.FORBIDDEN))
        .given(concertPermissionChecker)
        .checkParticipant(CONCERT_ID, AUTHOR_ID);

    assertThatThrownBy(
            () -> service.create(CONCERT_ID, AUTHOR_ID, request(FeedVisibility.ALL, null)))
        .isInstanceOf(BusinessException.class)
        .extracting(e -> ((BusinessException) e).getErrorCode())
        .isEqualTo(AuthErrorCode.FORBIDDEN);
    verifyNoInteractions(feedPostRepository);
  }

  @Test
  @DisplayName("작성: TEAM인데 내 밴드가 아닌 id가 섞이면 403 AUTH_005")
  void teamWithStrangerBandIsForbidden() {
    givenConcertExists(CONCERT_ID);
    givenParticipating(Set.of(BAND_A));

    assertThatThrownBy(
            () ->
                service.create(
                    CONCERT_ID,
                    AUTHOR_ID,
                    request(FeedVisibility.TEAM, List.of(BAND_A, STRANGER_BAND))))
        .isInstanceOf(BusinessException.class)
        .extracting(e -> ((BusinessException) e).getErrorCode())
        .isEqualTo(AuthErrorCode.FORBIDDEN);
    verifyNoInteractions(feedPostRepository);
  }

  // ---- 수정 ----

  @Test
  @DisplayName("수정: 작성자가 보내면 제목·밴드·사진·링크가 요청대로 전부 바뀐다")
  void updateReplacesEverything() {
    givenFeedExists();
    givenConcertExists(CONCERT_ID);
    givenParticipating(Set.of(BAND_A, BAND_B));
    FeedWriteRequest changed =
        new FeedWriteRequest(
            true,
            FeedVisibility.TEAM,
            List.of(BAND_B),
            "바뀐 제목",
            "바뀐 본문",
            List.of("feed/9.jpg"),
            List.of(),
            List.of("https://c.example"));

    service.update(FEED_ID, AUTHOR_ID, changed);

    FeedPost updated = feedPostRepository.findById(FEED_ID).orElseThrow();
    assertThat(updated.getTitle()).isEqualTo("바뀐 제목");
    assertThat(updated.isNotice()).isTrue();
    assertThat(updated.getBandIds()).containsExactly(BAND_B);
    assertThat(updated.getAttachments())
        .extracting(FeedAttachment::getFileKey)
        .containsExactly("feed/9.jpg");
    assertThat(updated.getLinks())
        .extracting(FeedLink::getUrl)
        .containsExactly("https://c.example");
  }

  private void givenBannedWord(FeedWriteRequest request) {
    willThrow(new BusinessException(ModerationErrorCode.BANNED_WORD))
        .given(bannedWordChecker)
        .check(request.title(), request.body());
  }

  @Test
  @DisplayName("작성: 제목·본문에 금지어가 있으면 MODERATION_001로 막고 저장하지 않는다")
  void createBannedWordRejected() {
    givenConcertExists(CONCERT_ID);
    givenParticipating(Set.of(BAND_A));
    FeedWriteRequest request = request(FeedVisibility.TEAM, List.of(BAND_A));
    givenBannedWord(request);

    assertThatThrownBy(() -> service.create(CONCERT_ID, AUTHOR_ID, request))
        .isInstanceOfSatisfying(
            BusinessException.class,
            e -> assertThat(e.getErrorCode()).isEqualTo(ModerationErrorCode.BANNED_WORD));
    verify(feedPostRepository, never()).save(any());
    verify(eventPublisher, never()).publishEvent(any());
  }

  @Test
  @DisplayName("수정: 제목·본문에 금지어가 있으면 MODERATION_001로 막고 글을 바꾸지 않는다")
  void updateBannedWordRejected() {
    givenFeedExists();
    givenConcertExists(CONCERT_ID);
    givenParticipating(Set.of(BAND_A));
    FeedWriteRequest request = request(FeedVisibility.TEAM, List.of(BAND_A));
    givenBannedWord(request);
    FeedPost feed = feedPostRepository.findById(FEED_ID).orElseThrow();
    String titleBefore = feed.getTitle();

    assertThatThrownBy(() -> service.update(FEED_ID, AUTHOR_ID, request))
        .isInstanceOfSatisfying(
            BusinessException.class,
            e -> assertThat(e.getErrorCode()).isEqualTo(ModerationErrorCode.BANNED_WORD));
    assertThat(feed.getTitle()).isEqualTo(titleBefore);
  }

  @Test
  @DisplayName("수정: 글이 없으면 404 CONCERT_004")
  void updateFeedNotFound() {
    given(feedPostRepository.findById(FEED_ID)).willReturn(Optional.empty());

    assertThatThrownBy(() -> service.update(FEED_ID, AUTHOR_ID, request(FeedVisibility.ALL, null)))
        .isInstanceOf(BusinessException.class)
        .extracting(e -> ((BusinessException) e).getErrorCode())
        .isEqualTo(ConcertErrorCode.FEED_NOT_FOUND);
  }

  @Test
  @DisplayName("수정·삭제: 공연이 삭제됐으면 404 CONCERT_001이고 작성자 확인으로 넘어가지 않는다")
  void deletedConcertBlocksUpdateAndDelete() {
    givenFeedExists();
    givenConcertMissing(CONCERT_ID);

    assertThatThrownBy(
            () -> service.update(FEED_ID, OTHER_USER_ID, request(FeedVisibility.ALL, null)))
        .isInstanceOf(BusinessException.class)
        .extracting(e -> ((BusinessException) e).getErrorCode())
        .isEqualTo(ConcertErrorCode.CONCERT_NOT_FOUND);
    assertThatThrownBy(() -> service.delete(FEED_ID, OTHER_USER_ID))
        .isInstanceOf(BusinessException.class)
        .extracting(e -> ((BusinessException) e).getErrorCode())
        .isEqualTo(ConcertErrorCode.CONCERT_NOT_FOUND);
    verifyNoInteractions(concertPermissionChecker);
  }

  @Test
  @DisplayName("수정: 작성자가 아니면 403 AUTH_005이고 멤버 확인도 하지 않는다")
  void updateByOtherUserIsForbidden() {
    givenFeedExists();
    givenConcertExists(CONCERT_ID);

    assertThatThrownBy(
            () -> service.update(FEED_ID, OTHER_USER_ID, request(FeedVisibility.ALL, null)))
        .isInstanceOf(BusinessException.class)
        .extracting(e -> ((BusinessException) e).getErrorCode())
        .isEqualTo(AuthErrorCode.FORBIDDEN);
    verifyNoInteractions(concertPermissionChecker);
  }

  @Test
  @DisplayName("수정: 작성자가 이제 참여 팀 멤버가 아니면(팀을 나감) 403 AUTH_005")
  void updateByAuthorWhoLeftTeamIsForbidden() {
    givenFeedExists();
    givenConcertExists(CONCERT_ID);
    willThrow(new BusinessException(AuthErrorCode.FORBIDDEN))
        .given(concertPermissionChecker)
        .checkParticipant(CONCERT_ID, AUTHOR_ID);

    assertThatThrownBy(() -> service.update(FEED_ID, AUTHOR_ID, request(FeedVisibility.ALL, null)))
        .isInstanceOf(BusinessException.class)
        .extracting(e -> ((BusinessException) e).getErrorCode())
        .isEqualTo(AuthErrorCode.FORBIDDEN);
  }

  // ---- 삭제 ----

  @Test
  @DisplayName("삭제: 작성자가 지우면 글을 삭제한다")
  void deleteRemovesFeed() {
    givenFeedExists();
    givenConcertExists(CONCERT_ID);

    service.delete(FEED_ID, AUTHOR_ID);

    verify(feedPostRepository).delete(any(FeedPost.class));
  }

  @Test
  @DisplayName("삭제: 작성자가 팀을 나갔어도 지울 수 있다 (멤버 확인을 하지 않는다)")
  void deleteByAuthorWhoLeftTeamSucceeds() {
    givenFeedExists();
    givenConcertExists(CONCERT_ID);

    service.delete(FEED_ID, AUTHOR_ID);

    verifyNoInteractions(concertPermissionChecker);
    verify(feedPostRepository).delete(any(FeedPost.class));
  }

  @Test
  @DisplayName("삭제: 글이 없으면 404 CONCERT_004, 작성자가 아니면 403 AUTH_005이고 지우지 않는다")
  void deleteNotFoundOrNotAuthor() {
    given(feedPostRepository.findById(FEED_ID))
        .willReturn(Optional.empty())
        .willReturn(Optional.of(savedFeed()));
    givenConcertExists(CONCERT_ID);

    assertThatThrownBy(() -> service.delete(FEED_ID, AUTHOR_ID))
        .isInstanceOf(BusinessException.class)
        .extracting(e -> ((BusinessException) e).getErrorCode())
        .isEqualTo(ConcertErrorCode.FEED_NOT_FOUND);
    assertThatThrownBy(() -> service.delete(FEED_ID, OTHER_USER_ID))
        .isInstanceOf(BusinessException.class)
        .extracting(e -> ((BusinessException) e).getErrorCode())
        .isEqualTo(AuthErrorCode.FORBIDDEN);
    verify(feedPostRepository, never()).delete(any(FeedPost.class));
  }

  // ---- 끝난 공연 (JECT-321) ----

  private void givenConcertEnded(Long concertId) {
    given(concertRepository.findWithoutLockByIdAndDeletedAtIsNull(concertId))
        .willReturn(Optional.of(ConcertFixture.endedConcert()));
  }

  @Test
  @DisplayName("작성: 끝난 공연이면 409 CONCERT_017이고 저장하지 않는다")
  void createEndedConcertRejected() {
    givenConcertEnded(CONCERT_ID);
    givenParticipating(Set.of(BAND_A));

    assertThatThrownBy(
            () -> service.create(CONCERT_ID, AUTHOR_ID, request(FeedVisibility.ALL, null)))
        .isInstanceOf(BusinessException.class)
        .extracting(e -> ((BusinessException) e).getErrorCode())
        .isEqualTo(ConcertErrorCode.CONCERT_ENDED);
    verifyNoInteractions(feedPostRepository);
  }

  @Test
  @DisplayName("작성: 끝난 공연이어도 참여 팀 멤버가 아니면 403이다")
  void createEndedByNonMemberIsForbidden() {
    givenConcertEnded(CONCERT_ID);
    willThrow(new BusinessException(AuthErrorCode.FORBIDDEN))
        .given(concertPermissionChecker)
        .checkParticipant(CONCERT_ID, AUTHOR_ID);

    assertThatThrownBy(
            () -> service.create(CONCERT_ID, AUTHOR_ID, request(FeedVisibility.ALL, null)))
        .isInstanceOf(BusinessException.class)
        .extracting(e -> ((BusinessException) e).getErrorCode())
        .isEqualTo(AuthErrorCode.FORBIDDEN);
  }

  @Test
  @DisplayName("수정: 끝난 공연이면 409 CONCERT_017이다")
  void updateEndedConcertRejected() {
    givenFeedExists();
    givenConcertEnded(CONCERT_ID);
    givenParticipating(Set.of(BAND_A));

    assertThatThrownBy(() -> service.update(FEED_ID, AUTHOR_ID, request(FeedVisibility.ALL, null)))
        .isInstanceOf(BusinessException.class)
        .extracting(e -> ((BusinessException) e).getErrorCode())
        .isEqualTo(ConcertErrorCode.CONCERT_ENDED);
  }

  @Test
  @DisplayName("삭제: 끝난 공연이어도 작성자는 자기 글을 지울 수 있다")
  void deleteEndedConcertAllowed() {
    givenFeedExists();
    givenConcertEnded(CONCERT_ID);

    service.delete(FEED_ID, AUTHOR_ID);

    verify(feedPostRepository).delete(any(FeedPost.class));
  }
}
