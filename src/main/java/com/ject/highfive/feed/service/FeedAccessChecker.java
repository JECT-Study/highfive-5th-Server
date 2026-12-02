package com.ject.highfive.feed.service;

import com.ject.highfive.concert.exception.ConcertErrorCode;
import com.ject.highfive.concert.repository.ConcertRepository;
import com.ject.highfive.concert.service.TempPermissionChecker;
import com.ject.highfive.feed.entity.FeedPost;
import com.ject.highfive.feed.entity.FeedVisibility;
import com.ject.highfive.feed.repository.FeedPostRepository;
import com.ject.highfive.global.exception.AuthErrorCode;
import com.ject.highfive.global.exception.BusinessException;
import java.util.Collections;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

// 댓글·반응이 글에 접근할 수 있는지 같은 기준으로 확인한다 (글 상세 4.4와 같음, 231도 재사용).
// 순서: 글 존재(404) → 공연 존재(404) → 참여 팀 멤버(403) → TEAM 글이면 공개 대상 밴드의 멤버(403).
// JECT-72(공통 권한)가 나오면 TempPermissionChecker 호출부를 바꾼다
@Component
@RequiredArgsConstructor
public class FeedAccessChecker {

  private final FeedPostRepository feedPostRepository;
  private final ConcertRepository concertRepository;
  private final TempPermissionChecker tempPermissionChecker;

  // 삭제된 공연의 글은 조회에서 빠지므로 막는다 (의사결정 D15). 멤버 여부는 보지 않는다 (댓글 삭제용)
  public FeedPost loadExisting(Long feedId) {
    FeedPost feed =
        feedPostRepository
            .findById(feedId)
            .orElseThrow(() -> new BusinessException(ConcertErrorCode.FEED_NOT_FOUND));
    concertRepository
        .findWithoutLockByIdAndDeletedAtIsNull(feed.getConcertId())
        .orElseThrow(() -> new BusinessException(ConcertErrorCode.CONCERT_NOT_FOUND));
    return feed;
  }

  public FeedPost loadReadable(Long feedId, Long userId) {
    FeedPost feed = loadExisting(feedId);
    Set<Long> myBandIds = tempPermissionChecker.findParticipantBandIds(feed.getConcertId(), userId);
    if (feed.getVisibility() == FeedVisibility.TEAM
        && Collections.disjoint(feed.getBandIds(), myBandIds)) {
      throw new BusinessException(AuthErrorCode.FORBIDDEN);
    }
    return feed;
  }
}
