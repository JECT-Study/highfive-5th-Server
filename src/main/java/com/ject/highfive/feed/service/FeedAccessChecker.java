package com.ject.highfive.feed.service;

import com.ject.highfive.concert.entity.Concert;
import com.ject.highfive.concert.exception.ConcertErrorCode;
import com.ject.highfive.concert.repository.ConcertRepository;
import com.ject.highfive.concert.service.ConcertPermissionChecker;
import com.ject.highfive.feed.entity.FeedPost;
import com.ject.highfive.feed.entity.FeedVisibility;
import com.ject.highfive.feed.repository.FeedPostRepository;
import com.ject.highfive.global.exception.AuthErrorCode;
import com.ject.highfive.global.exception.BusinessException;
import java.time.Clock;
import java.time.LocalDate;
import java.util.Collections;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

// 댓글·반응이 글에 접근할 수 있는지 같은 기준으로 확인한다 (글 상세 4.4와 같음, 231도 재사용).
// 순서: 글 존재(404) → 공연 존재(404) → 참여 팀 멤버(403) → TEAM 글이면 공개 대상 밴드의 멤버(403).
@Component
@RequiredArgsConstructor
public class FeedAccessChecker {

  private final FeedPostRepository feedPostRepository;
  private final ConcertRepository concertRepository;
  private final ConcertPermissionChecker concertPermissionChecker;
  private final Clock clock;

  // 삭제된 공연의 글은 조회에서 빠지므로 막는다 (의사결정 D15). 멤버 여부는 보지 않는다 (댓글 삭제용)
  public FeedPost loadExisting(Long feedId) {
    FeedPost feed = findFeed(feedId);
    findConcert(feed);
    return feed;
  }

  public FeedPost loadReadable(Long feedId, Long userId) {
    FeedPost feed = loadExisting(feedId);
    checkReadable(feed, userId);
    return feed;
  }

  // 쓰기(댓글·반응 누르기)용. 권한(403)을 본 뒤 끝난 공연(409)을 본다
  public FeedPost loadWritable(Long feedId, Long userId) {
    FeedPost feed = findFeed(feedId);
    Concert concert = findConcert(feed);
    checkReadable(feed, userId);
    concert.checkNotEnded(LocalDate.now(clock));
    return feed;
  }

  private FeedPost findFeed(Long feedId) {
    return feedPostRepository
        .findById(feedId)
        .orElseThrow(() -> new BusinessException(ConcertErrorCode.FEED_NOT_FOUND));
  }

  private Concert findConcert(FeedPost feed) {
    return concertRepository
        .findWithoutLockByIdAndDeletedAtIsNull(feed.getConcertId())
        .orElseThrow(() -> new BusinessException(ConcertErrorCode.CONCERT_NOT_FOUND));
  }

  private void checkReadable(FeedPost feed, Long userId) {
    Set<Long> myBandIds = concertPermissionChecker.checkParticipant(feed.getConcertId(), userId);
    if (feed.getVisibility() == FeedVisibility.TEAM
        && Collections.disjoint(feed.getBandIds(), myBandIds)) {
      throw new BusinessException(AuthErrorCode.FORBIDDEN);
    }
  }
}
