package com.ject.highfive.feed.service;

import com.ject.highfive.band.entity.Band;
import com.ject.highfive.band.repository.BandRepository;
import com.ject.highfive.concert.repository.ConcertRepository;
import com.ject.highfive.concert.service.TempPermissionChecker;
import com.ject.highfive.feed.dto.FeedAuthorResponse;
import com.ject.highfive.feed.dto.FeedBandResponse;
import com.ject.highfive.feed.dto.FeedDetailResponse;
import com.ject.highfive.feed.entity.FeedPost;
import com.ject.highfive.feed.repository.FeedCommentRepository;
import com.ject.highfive.feed.repository.FeedPostRepository;
import com.ject.highfive.feed.repository.FeedReactionRepository;
import com.ject.highfive.user.repository.UserRepository;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

// 피드 읽기 전용. 목록·공지는 글 한 페이지를 읽고 딸린 값을 글 id 목록으로 일괄 조회한다 (N+1 방지, 스펙 3.6)
@Service
@Transactional(readOnly = true)
@RequiredArgsConstructor
public class FeedQueryService {

  private final FeedAccessChecker accessChecker;
  private final ConcertRepository concertRepository;
  private final TempPermissionChecker tempPermissionChecker;
  private final FeedPostRepository feedPostRepository;
  private final FeedCommentRepository commentRepository;
  private final FeedReactionRepository reactionRepository;
  private final UserRepository userRepository;
  private final BandRepository bandRepository;
  private final FeedFileUrlResolver fileUrls;

  public FeedDetailResponse detail(Long feedId, Long userId) {
    FeedPost feed = accessChecker.loadReadable(feedId, userId);
    FeedAuthorResponse author =
        FeedAuthorResponse.from(userRepository.findById(feed.getAuthorUserId()).orElseThrow());
    return FeedDetailResponse.of(
        feed,
        fileUrls,
        author,
        bands(feed.getBandIds()),
        reactionRepository.countByIdPostId(feedId),
        reactionRepository.existsByIdPostIdAndIdUserId(feedId, userId),
        userId);
  }

  // 밴드 id 오름차순. 이름은 지금의 밴드 이름이다
  private List<FeedBandResponse> bands(Collection<Long> bandIds) {
    return bandRepository.findAllById(bandIds).stream()
        .sorted(Comparator.comparing(Band::getId))
        .map(FeedBandResponse::from)
        .toList();
  }
}
