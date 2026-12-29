package com.ject.highfive.feed.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.willThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import com.ject.highfive.concert.exception.ConcertErrorCode;
import com.ject.highfive.feed.dto.FeedCommentCreateRequest;
import com.ject.highfive.feed.dto.FeedCommentCreateResponse;
import com.ject.highfive.feed.dto.FeedCommentResponse;
import com.ject.highfive.feed.entity.FeedComment;
import com.ject.highfive.feed.entity.FeedPost;
import com.ject.highfive.feed.entity.FeedVisibility;
import com.ject.highfive.feed.repository.FeedCommentRepository;
import com.ject.highfive.global.common.response.PageResponse;
import com.ject.highfive.global.exception.AuthErrorCode;
import com.ject.highfive.global.exception.BusinessException;
import com.ject.highfive.moderation.exception.ModerationErrorCode;
import com.ject.highfive.moderation.service.BannedWordChecker;
import com.ject.highfive.support.FeedFixture;
import com.ject.highfive.user.entity.User;
import com.ject.highfive.user.entity.UserStatus;
import com.ject.highfive.user.repository.UserRepository;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.test.util.ReflectionTestUtils;

@ExtendWith(MockitoExtension.class)
class FeedCommentServiceTest {

  private static final Long FEED_ID = 40L;
  private static final Long COMMENT_ID = 101L;
  private static final Long ME = 9L;
  private static final Long OTHER = 8L;

  @Mock FeedAccessChecker accessChecker;
  @Mock FeedCommentRepository commentRepository;
  @Mock UserRepository userRepository;
  @Mock ApplicationEventPublisher eventPublisher;
  @Mock BannedWordChecker bannedWordChecker;
  @InjectMocks FeedCommentService service;

  private FeedPost feed() {
    return FeedFixture.feed(12L, 7L, FeedVisibility.ALL, Set.of(3L));
  }

  private FeedComment comment(Long id, Long authorId, String body) {
    FeedComment comment =
        FeedComment.builder().postId(FEED_ID).authorUserId(authorId).body(body).build();
    ReflectionTestUtils.setField(comment, "id", id);
    ReflectionTestUtils.setField(comment, "createdAt", LocalDateTime.of(2026, 11, 11, 11, 0));
    return comment;
  }

  private User user(Long id, String nickname, String profileImageUrl) {
    User user = User.signUp();
    ReflectionTestUtils.setField(user, "id", id);
    user.updateProfile(nickname, profileImageUrl);
    return user;
  }

  // 탈퇴해도 닉네임·프로필 이미지가 행에 남아 있을 수 있다. 상태(WITHDRAWN)로 가려야 한다
  private User withdrawnUser(Long id) {
    User user = user(id, "탈퇴자닉네임", "https://img/withdrawn");
    ReflectionTestUtils.setField(user, "status", UserStatus.WITHDRAWN);
    return user;
  }

  // ---- 목록 ----

  @Test
  @DisplayName("목록: 오래된순 id 정렬로 해당 페이지(1부터)를 읽고, 작성자 정보와 isMine을 채운다")
  void listMapsAuthorAndIsMine() {
    given(accessChecker.loadReadable(FEED_ID, ME)).willReturn(feed());
    FeedComment mine = comment(100L, ME, "내 댓글");
    FeedComment others = comment(101L, OTHER, "남의 댓글");
    given(commentRepository.findByPostId(any(), any(Pageable.class)))
        .willReturn(new PageImpl<>(List.of(mine, others), PageRequest.of(1, 2), 5));
    given(userRepository.findAllById(any()))
        .willReturn(List.of(user(ME, "기타리스트", "https://img/me"), user(OTHER, "드러머", null)));

    PageResponse<FeedCommentResponse> response = service.list(FEED_ID, ME, 2, 2);

    ArgumentCaptor<Pageable> pageable = ArgumentCaptor.forClass(Pageable.class);
    verify(commentRepository).findByPostId(any(), pageable.capture());
    assertThat(pageable.getValue().getPageNumber()).isEqualTo(1); // page 2 → 0부터 센 1
    assertThat(pageable.getValue().getPageSize()).isEqualTo(2);
    assertThat(pageable.getValue().getSort().getOrderFor("id").isAscending()).isTrue();
    assertThat(response.page()).isEqualTo(2);
    assertThat(response.totalElements()).isEqualTo(5);
    assertThat(response.content()).hasSize(2);
    FeedCommentResponse first = response.content().get(0);
    assertThat(first.commentId()).isEqualTo(100L);
    assertThat(first.isMine()).isTrue();
    assertThat(first.author().nickname()).isEqualTo("기타리스트");
    assertThat(first.author().profileImageUrl()).isEqualTo("https://img/me");
    assertThat(response.content().get(1).isMine()).isFalse();
  }

  @Test
  @DisplayName("목록: 탈퇴한 작성자는 닉네임·이미지가 남아 있어도 '탈퇴한 사용자'로 나오고 나머지 댓글은 그대로 나온다")
  void listShowsWithdrawnAuthor() {
    given(accessChecker.loadReadable(FEED_ID, ME)).willReturn(feed());
    given(commentRepository.findByPostId(any(), any(Pageable.class)))
        .willReturn(
            new PageImpl<>(
                List.of(comment(100L, OTHER, "탈퇴자 댓글"), comment(101L, ME, "내 댓글")),
                PageRequest.of(0, 10),
                2));
    given(userRepository.findAllById(any()))
        .willReturn(List.of(withdrawnUser(OTHER), user(ME, "기타리스트", null)));

    PageResponse<FeedCommentResponse> response = service.list(FEED_ID, ME, 1, 10);

    assertThat(response.content().get(0).author().nickname()).isEqualTo("탈퇴한 사용자");
    assertThat(response.content().get(0).author().profileImageUrl()).isNull();
    assertThat(response.content().get(1).author().nickname()).isEqualTo("기타리스트");
  }

  @Test
  @DisplayName("목록: 글 접근 검사에서 막히면 그 예외를 그대로 던지고 댓글을 읽지 않는다")
  void listStopsWhenNotReadable() {
    given(accessChecker.loadReadable(FEED_ID, ME))
        .willThrow(new BusinessException(AuthErrorCode.FORBIDDEN));

    assertThatThrownBy(() -> service.list(FEED_ID, ME, 1, 10))
        .isInstanceOf(BusinessException.class);
    verify(commentRepository, never()).findByPostId(any(), any(Pageable.class));
  }

  // ---- 작성 ----

  @Test
  @DisplayName("작성: 접근 검사를 통과하면 글 id·작성자·본문을 저장하고 commentId를 돌려준다")
  void createSavesComment() {
    given(accessChecker.loadWritable(FEED_ID, ME)).willReturn(feed());
    given(commentRepository.save(any(FeedComment.class)))
        .willAnswer(
            invocation -> {
              FeedComment saved = invocation.getArgument(0);
              ReflectionTestUtils.setField(saved, "id", COMMENT_ID);
              return saved;
            });

    FeedCommentCreateResponse response =
        service.create(FEED_ID, ME, new FeedCommentCreateRequest("확인했습니다!"));

    assertThat(response.commentId()).isEqualTo(COMMENT_ID);
    ArgumentCaptor<FeedComment> captor = ArgumentCaptor.forClass(FeedComment.class);
    verify(commentRepository).save(captor.capture());
    assertThat(captor.getValue().getPostId()).isEqualTo(FEED_ID);
    assertThat(captor.getValue().getAuthorUserId()).isEqualTo(ME);
    assertThat(captor.getValue().getBody()).isEqualTo("확인했습니다!");
    verify(eventPublisher)
        .publishEvent(
            new FeedCommentCreatedEvent(12L, FEED_ID, 7L, ME, FeedVisibility.ALL, Set.of()));
  }

  @Test
  @DisplayName("작성: 본문에 금지어가 있으면 MODERATION_001로 막고 저장하지 않는다")
  void createBannedWordRejected() {
    given(accessChecker.loadWritable(FEED_ID, ME)).willReturn(feed());
    willThrow(new BusinessException(ModerationErrorCode.BANNED_WORD))
        .given(bannedWordChecker)
        .check("나쁜 댓글");

    assertThatThrownBy(() -> service.create(FEED_ID, ME, new FeedCommentCreateRequest("나쁜 댓글")))
        .isInstanceOfSatisfying(
            BusinessException.class,
            e -> assertThat(e.getErrorCode()).isEqualTo(ModerationErrorCode.BANNED_WORD));
    verify(commentRepository, never()).save(any());
    verify(eventPublisher, never()).publishEvent(any());
  }

  @Test
  @DisplayName("작성: 접근 검사에서 막히면 저장하지 않는다")
  void createStopsWhenNotReadable() {
    given(accessChecker.loadWritable(FEED_ID, ME))
        .willThrow(new BusinessException(AuthErrorCode.FORBIDDEN));

    assertThatThrownBy(() -> service.create(FEED_ID, ME, new FeedCommentCreateRequest("본문")))
        .isInstanceOf(BusinessException.class);
    verify(commentRepository, never()).save(any());
    verify(eventPublisher, never()).publishEvent(any());
  }

  @Test
  @DisplayName("작성: 끝난 공연이면 그 예외를 그대로 던지고 저장하지 않는다")
  void createStopsWhenConcertEnded() {
    given(accessChecker.loadWritable(FEED_ID, ME))
        .willThrow(new BusinessException(ConcertErrorCode.CONCERT_ENDED));

    assertThatThrownBy(() -> service.create(FEED_ID, ME, new FeedCommentCreateRequest("본문")))
        .isInstanceOfSatisfying(
            BusinessException.class,
            e -> assertThat(e.getErrorCode()).isEqualTo(ConcertErrorCode.CONCERT_ENDED));
    verify(commentRepository, never()).save(any());
    verify(eventPublisher, never()).publishEvent(any());
  }

  // ---- 삭제 ----

  @Test
  @DisplayName("삭제: 작성자 본인이면 지운다. 참여 팀 멤버 확인은 하지 않아 팀을 나간 작성자도 지울 수 있다")
  void deleteByAuthor() {
    FeedComment mine = comment(COMMENT_ID, ME, "내 댓글");
    given(accessChecker.loadExisting(FEED_ID)).willReturn(feed());
    given(commentRepository.findByIdAndPostId(COMMENT_ID, FEED_ID)).willReturn(Optional.of(mine));

    service.delete(FEED_ID, COMMENT_ID, ME);

    verify(commentRepository).delete(mine);
    verify(accessChecker, never()).loadReadable(any(), any());
  }

  @Test
  @DisplayName("삭제: 댓글이 없거나 다른 글의 댓글이면 404 CONCERT_005")
  void deleteCommentMissingOrOtherPost() {
    given(accessChecker.loadExisting(FEED_ID)).willReturn(feed());
    given(commentRepository.findByIdAndPostId(COMMENT_ID, FEED_ID)).willReturn(Optional.empty());

    assertThatThrownBy(() -> service.delete(FEED_ID, COMMENT_ID, ME))
        .isInstanceOfSatisfying(
            BusinessException.class,
            e -> assertThat(e.getErrorCode()).isEqualTo(ConcertErrorCode.COMMENT_NOT_FOUND));
    verify(commentRepository, never()).delete(any());
  }

  @Test
  @DisplayName("삭제: 남의 댓글이면 403 AUTH_005")
  void deleteOthersComment() {
    given(accessChecker.loadExisting(FEED_ID)).willReturn(feed());
    given(commentRepository.findByIdAndPostId(COMMENT_ID, FEED_ID))
        .willReturn(Optional.of(comment(COMMENT_ID, OTHER, "남의 댓글")));

    assertThatThrownBy(() -> service.delete(FEED_ID, COMMENT_ID, ME))
        .isInstanceOfSatisfying(
            BusinessException.class,
            e -> assertThat(e.getErrorCode()).isEqualTo(AuthErrorCode.FORBIDDEN));
    verify(commentRepository, never()).delete(any());
  }

  @Test
  @DisplayName("삭제: 글이나 공연이 없으면 접근 검사의 404를 그대로 던진다")
  void deleteStopsWhenFeedMissing() {
    given(accessChecker.loadExisting(FEED_ID))
        .willThrow(new BusinessException(ConcertErrorCode.FEED_NOT_FOUND));

    assertThatThrownBy(() -> service.delete(FEED_ID, COMMENT_ID, ME))
        .isInstanceOf(BusinessException.class);
    verify(commentRepository, never()).findByIdAndPostId(any(), any());
  }
}
