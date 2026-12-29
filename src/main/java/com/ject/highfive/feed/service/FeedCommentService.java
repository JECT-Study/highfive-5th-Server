package com.ject.highfive.feed.service;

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
import com.ject.highfive.moderation.service.BannedWordChecker;
import com.ject.highfive.user.entity.User;
import com.ject.highfive.user.repository.UserRepository;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

// 목록·작성은 글 접근 검사(글 → 공연 → 참여 팀 멤버 → TEAM 공개 밴드), 작성은 이어서 금지어(400), 삭제는 글·공연 존재 → 댓글 → 작성자 순.
// 삭제는 멤버 확인을 하지 않아 팀을 나간 작성자도 자기 댓글을 지울 수 있다 (스펙 3.6)
@Service
@Transactional
@RequiredArgsConstructor
public class FeedCommentService {

  private final FeedAccessChecker accessChecker;
  private final FeedCommentRepository commentRepository;
  private final UserRepository userRepository;
  private final ApplicationEventPublisher eventPublisher;
  private final BannedWordChecker bannedWordChecker;

  @Transactional(readOnly = true)
  public PageResponse<FeedCommentResponse> list(Long feedId, Long userId, int page, int size) {
    accessChecker.loadReadable(feedId, userId);
    Page<FeedComment> comments =
        commentRepository.findByPostId(feedId, PageRequest.of(page - 1, size, Sort.by("id")));
    Map<Long, User> authors =
        userRepository
            .findAllById(comments.stream().map(FeedComment::getAuthorUserId).distinct().toList())
            .stream()
            .collect(Collectors.toMap(User::getId, Function.identity()));
    return PageResponse.from(
        comments.map(c -> FeedCommentResponse.of(c, authors.get(c.getAuthorUserId()), userId)));
  }

  public FeedCommentCreateResponse create(
      Long feedId, Long userId, FeedCommentCreateRequest request) {
    FeedPost feed = accessChecker.loadWritable(feedId, userId);
    bannedWordChecker.check(request.body());
    FeedComment comment = commentRepository.save(request.toEntity(feedId, userId));
    eventPublisher.publishEvent(
        new FeedCommentCreatedEvent(
            feed.getConcertId(),
            feedId,
            feed.getAuthorUserId(),
            userId,
            feed.getVisibility(),
            // 전체 공개 글은 받는 사람을 고를 때 공개 밴드를 보지 않으므로 읽지 않는다(지연 로딩 SELECT 절약)
            feed.getVisibility() == FeedVisibility.TEAM ? feed.getBandIds() : Set.of()));
    return FeedCommentCreateResponse.from(comment);
  }

  public void delete(Long feedId, Long commentId, Long userId) {
    accessChecker.loadExisting(feedId);
    FeedComment comment =
        commentRepository
            .findByIdAndPostId(commentId, feedId)
            .orElseThrow(() -> new BusinessException(ConcertErrorCode.COMMENT_NOT_FOUND));
    if (!comment.getAuthorUserId().equals(userId)) {
      throw new BusinessException(AuthErrorCode.FORBIDDEN);
    }
    commentRepository.delete(comment);
  }
}
