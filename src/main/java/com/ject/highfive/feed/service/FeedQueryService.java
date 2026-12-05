package com.ject.highfive.feed.service;

import com.ject.highfive.band.entity.Band;
import com.ject.highfive.band.repository.BandRepository;
import com.ject.highfive.concert.exception.ConcertErrorCode;
import com.ject.highfive.concert.repository.ConcertRepository;
import com.ject.highfive.concert.service.ConcertPermissionChecker;
import com.ject.highfive.feed.dto.FeedAuthorResponse;
import com.ject.highfive.feed.dto.FeedBandResponse;
import com.ject.highfive.feed.dto.FeedDetailResponse;
import com.ject.highfive.feed.dto.FeedListItemResponse;
import com.ject.highfive.feed.dto.FeedNoticeItemResponse;
import com.ject.highfive.feed.entity.FeedPost;
import com.ject.highfive.feed.entity.FeedScope;
import com.ject.highfive.feed.entity.FeedSort;
import com.ject.highfive.feed.repository.FeedCommentRepository;
import com.ject.highfive.feed.repository.FeedPostRepository;
import com.ject.highfive.feed.repository.FeedReactionRepository;
import com.ject.highfive.feed.repository.PostCount;
import com.ject.highfive.global.common.response.PageResponse;
import com.ject.highfive.global.exception.BusinessException;
import com.ject.highfive.user.entity.User;
import com.ject.highfive.user.repository.UserRepository;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

// 피드 읽기 전용. 목록·공지는 글 한 페이지를 읽고 딸린 값을 글 id 목록으로 일괄 조회한다 (N+1 방지, 스펙 3.6)
@Service
@Transactional(readOnly = true)
@RequiredArgsConstructor
public class FeedQueryService {

  private final FeedAccessChecker accessChecker;
  private final ConcertRepository concertRepository;
  private final ConcertPermissionChecker concertPermissionChecker;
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

  public PageResponse<FeedListItemResponse> list(
      Long concertId, Long userId, FeedScope scope, FeedSort sort, int page, int size) {
    Set<Long> myBandIds = loadMyBandIds(concertId, userId);
    Sort order =
        sort == FeedSort.OLDEST
            ? Sort.by(Sort.Direction.ASC, "createdAt", "id")
            : Sort.by(Sort.Direction.DESC, "createdAt", "id");
    Page<FeedPost> posts =
        feedPostRepository.findVisible(
            concertId,
            false,
            myBandIds,
            scope == FeedScope.TEAM,
            PageRequest.of(page - 1, size, order));
    if (posts.isEmpty()) {
      return emptyPage(posts, page, size);
    }
    List<Long> postIds = posts.stream().map(FeedPost::getId).toList();
    Map<Long, FeedAuthorResponse> authors = authors(posts.getContent());
    Map<Long, List<FeedBandResponse>> bands = bandsByPost(postIds);
    Map<Long, String> thumbnails = thumbnails(postIds);
    Map<Long, Long> commentCounts = counts(commentRepository.countByPostIds(postIds));
    Map<Long, Long> reactionCounts = counts(reactionRepository.countByPostIds(postIds));
    Set<Long> reacted = Set.copyOf(reactionRepository.findReactedPostIds(postIds, userId));
    return PageResponse.from(
        posts.map(
            p ->
                FeedListItemResponse.of(
                    p,
                    thumbnails.get(p.getId()),
                    authors.get(p.getAuthorUserId()),
                    bands.getOrDefault(p.getId(), List.of()),
                    commentCounts.getOrDefault(p.getId(), 0L),
                    reactionCounts.getOrDefault(p.getId(), 0L),
                    reacted.contains(p.getId()),
                    userId)));
  }

  public PageResponse<FeedNoticeItemResponse> listNotices(
      Long concertId, Long userId, FeedScope scope, int page, int size) {
    Set<Long> myBandIds = loadMyBandIds(concertId, userId);
    Page<FeedPost> posts =
        feedPostRepository.findVisible(
            concertId,
            true,
            myBandIds,
            scope == FeedScope.TEAM,
            PageRequest.of(page - 1, size, Sort.by(Sort.Direction.DESC, "createdAt", "id")));
    if (posts.isEmpty()) {
      return emptyPage(posts, page, size);
    }
    Map<Long, FeedAuthorResponse> authors = authors(posts.getContent());
    Map<Long, List<FeedBandResponse>> bands =
        bandsByPost(posts.stream().map(FeedPost::getId).toList());
    return PageResponse.from(
        posts.map(
            p ->
                FeedNoticeItemResponse.of(
                    p,
                    authors.get(p.getAuthorUserId()),
                    bands.getOrDefault(p.getId(), List.of()))));
  }

  // 글이 없으면 딸린 값을 일괄 조회하지 않고 빈 페이지를 돌려준다. page는 1부터 센 값이다
  private static <T> PageResponse<T> emptyPage(Page<FeedPost> posts, int page, int size) {
    return new PageResponse<>(
        List.of(), page, size, posts.getTotalElements(), posts.getTotalPages(), false);
  }

  // 공연 존재(404) → 참여 팀 멤버(403). 반환은 내 참여 밴드 id
  private Set<Long> loadMyBandIds(Long concertId, Long userId) {
    concertRepository
        .findWithoutLockByIdAndDeletedAtIsNull(concertId)
        .orElseThrow(() -> new BusinessException(ConcertErrorCode.CONCERT_NOT_FOUND));
    return concertPermissionChecker.checkParticipant(concertId, userId);
  }

  private Map<Long, FeedAuthorResponse> authors(List<FeedPost> posts) {
    return userRepository
        .findAllById(posts.stream().map(FeedPost::getAuthorUserId).distinct().toList())
        .stream()
        .collect(Collectors.toMap(User::getId, FeedAuthorResponse::from));
  }

  // 글 id → 밴드 목록(밴드 id 오름차순). 글마다 지연 로딩하지 않고 한 번에 읽는다
  private Map<Long, List<FeedBandResponse>> bandsByPost(List<Long> postIds) {
    List<FeedPostRepository.PostBand> rows = feedPostRepository.findBandRows(postIds);
    Map<Long, FeedBandResponse> byBandId =
        bands(rows.stream().map(FeedPostRepository.PostBand::getBandId).distinct().toList())
            .stream()
            .collect(Collectors.toMap(FeedBandResponse::bandId, Function.identity()));
    return rows.stream()
        .filter(r -> byBandId.containsKey(r.getBandId()))
        .collect(
            Collectors.groupingBy(
                FeedPostRepository.PostBand::getPostId,
                Collectors.mapping(
                    r -> byBandId.get(r.getBandId()),
                    Collectors.collectingAndThen(
                        Collectors.toList(),
                        l ->
                            l.stream()
                                .sorted(Comparator.comparing(FeedBandResponse::bandId))
                                .toList()))));
  }

  // sortOrder 오름차순으로 온 사진 중 글마다 첫 장
  private Map<Long, String> thumbnails(List<Long> postIds) {
    Map<Long, String> thumbnails = new HashMap<>();
    for (FeedPostRepository.PostImage row : feedPostRepository.findImageRows(postIds)) {
      thumbnails.putIfAbsent(row.getPostId(), fileUrls.resolve(row.getFileKey()));
    }
    return thumbnails;
  }

  private Map<Long, Long> counts(List<PostCount> rows) {
    return rows.stream().collect(Collectors.toMap(PostCount::getPostId, PostCount::getCount));
  }

  // 밴드 id 오름차순. 이름은 지금의 밴드 이름이다
  private List<FeedBandResponse> bands(Collection<Long> bandIds) {
    return bandRepository.findAllById(bandIds).stream()
        .sorted(Comparator.comparing(Band::getId))
        .map(FeedBandResponse::from)
        .toList();
  }
}
