package com.ject.highfive.feed.service;

import com.ject.highfive.concert.entity.Concert;
import com.ject.highfive.concert.exception.ConcertErrorCode;
import com.ject.highfive.concert.repository.ConcertRepository;
import com.ject.highfive.concert.service.ConcertPermissionChecker;
import com.ject.highfive.feed.dto.FeedCreateResponse;
import com.ject.highfive.feed.dto.FeedWriteRequest;
import com.ject.highfive.feed.entity.FeedPost;
import com.ject.highfive.feed.entity.FeedVisibility;
import com.ject.highfive.feed.repository.FeedPostRepository;
import com.ject.highfive.global.exception.AuthErrorCode;
import com.ject.highfive.global.exception.BusinessException;
import com.ject.highfive.moderation.service.BannedWordChecker;
import java.time.Clock;
import java.time.LocalDate;
import java.util.HashSet;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

// 작성 검사 순서: 공연 존재(404) → 참여 팀 멤버(403) → 끝난 공연(409) → 밴드 확정(403) → 금지어(400)
// 수정 검사 순서: 글 존재(404) → 공연 존재(404) → 작성자(403) → 참여 팀 멤버(403) → 끝난 공연(409) → 밴드 확정(403) → 금지어(400)
// 삭제 검사 순서: 글 존재(404) → 공연 존재(404) → 작성자(403). 팀을 나간 작성자도 자기 글은 지울 수 있다
// 같은 작성자가 두 기기에서 동시에 수정·삭제하면 오류가 날 수 있지만 락은 쓰지 않는다 (스펙 4.6)
@Service
@Transactional
@RequiredArgsConstructor
public class FeedService {

  private final FeedPostRepository feedPostRepository;
  private final ConcertRepository concertRepository;
  private final ConcertPermissionChecker concertPermissionChecker;
  private final ApplicationEventPublisher eventPublisher;
  private final BannedWordChecker bannedWordChecker;
  private final Clock clock;

  public FeedCreateResponse create(Long concertId, Long userId, FeedWriteRequest request) {
    Concert concert = findConcert(concertId);
    Set<Long> myBandIds = concertPermissionChecker.checkParticipant(concertId, userId);
    concert.checkNotEnded(LocalDate.now(clock));
    Set<Long> bandIds = resolveBandIds(request, myBandIds);
    bannedWordChecker.check(request.title(), request.body());
    FeedPost feed = feedPostRepository.save(request.toEntity(concertId, userId, bandIds));
    if (feed.isNotice()) {
      eventPublisher.publishEvent(
          new FeedNoticePostedEvent(
              concertId,
              feed.getId(),
              userId,
              feed.getTitle(),
              feed.getVisibility(),
              feed.getBandIds()));
    }
    return FeedCreateResponse.from(feed);
  }

  public void update(Long feedId, Long userId, FeedWriteRequest request) {
    FeedPost feed = findFeed(feedId);
    Concert concert = findConcert(feed.getConcertId());
    checkAuthor(feed, userId);
    Set<Long> myBandIds = concertPermissionChecker.checkParticipant(feed.getConcertId(), userId);
    concert.checkNotEnded(LocalDate.now(clock));
    Set<Long> bandIds = resolveBandIds(request, myBandIds);
    bannedWordChecker.check(request.title(), request.body());
    request.applyTo(feed, bandIds);
  }

  public void delete(Long feedId, Long userId) {
    FeedPost feed = findFeed(feedId);
    findConcert(feed.getConcertId());
    checkAuthor(feed, userId);
    feedPostRepository.delete(feed);
  }

  private FeedPost findFeed(Long feedId) {
    return feedPostRepository
        .findById(feedId)
        .orElseThrow(() -> new BusinessException(ConcertErrorCode.FEED_NOT_FOUND));
  }

  // 삭제된 공연의 글은 조회에서 빠지므로 수정·삭제도 막는다 (의사결정 D15)
  private Concert findConcert(Long concertId) {
    return concertRepository
        .findWithoutLockByIdAndDeletedAtIsNull(concertId)
        .orElseThrow(() -> new BusinessException(ConcertErrorCode.CONCERT_NOT_FOUND));
  }

  private void checkAuthor(FeedPost feed, Long userId) {
    if (!feed.getAuthorUserId().equals(userId)) {
      throw new BusinessException(AuthErrorCode.FORBIDDEN);
    }
  }

  // ALL은 요청의 bandIds를 믿지 않는다. 믿으면 남의 밴드 이름이 카드에 찍힌다
  private Set<Long> resolveBandIds(FeedWriteRequest request, Set<Long> myBandIds) {
    if (request.visibility() == FeedVisibility.ALL) {
      return myBandIds;
    }
    Set<Long> requested = new HashSet<>(request.bandIds());
    if (!myBandIds.containsAll(requested)) {
      throw new BusinessException(AuthErrorCode.FORBIDDEN);
    }
    return requested;
  }
}
