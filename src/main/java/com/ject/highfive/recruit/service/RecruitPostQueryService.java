package com.ject.highfive.recruit.service;

import com.ject.highfive.band.entity.Band;
import com.ject.highfive.band.entity.BandGenre;
import com.ject.highfive.band.entity.BandMemberStatus;
import com.ject.highfive.band.entity.BandRegionDistrict;
import com.ject.highfive.band.entity.BandRole;
import com.ject.highfive.band.entity.BandStatus;
import com.ject.highfive.band.repository.BandGenreRepository;
import com.ject.highfive.band.repository.BandMemberRepository;
import com.ject.highfive.band.repository.BandRegionDistrictRepository;
import com.ject.highfive.band.repository.BandRepository;
import com.ject.highfive.band.repository.BandSpecifications;
import com.ject.highfive.band.service.BandMemberCounter;
import com.ject.highfive.concert.entity.ConcertTeam;
import com.ject.highfive.concert.entity.ConcertTeamStatus;
import com.ject.highfive.concert.entity.SetlistItem;
import com.ject.highfive.concert.repository.ConcertTeamRepository;
import com.ject.highfive.concert.repository.JoinedTeamCount;
import com.ject.highfive.concert.repository.SetlistItemRepository;
import com.ject.highfive.concert.service.ConcertPermissionChecker;
import com.ject.highfive.global.common.response.PageResponse;
import com.ject.highfive.global.exception.BusinessException;
import com.ject.highfive.recruit.dto.BandSearchRequest;
import com.ject.highfive.recruit.dto.BandSummaryResponse;
import com.ject.highfive.recruit.dto.RecruitPostDetailResponse;
import com.ject.highfive.recruit.dto.RecruitPostSearchRequest;
import com.ject.highfive.recruit.dto.RecruitPostSummaryResponse;
import com.ject.highfive.recruit.entity.RecruitPost;
import com.ject.highfive.recruit.entity.RecruitPostFavorite;
import com.ject.highfive.recruit.exception.RecruitErrorCode;
import com.ject.highfive.recruit.repository.RecruitPostFavoriteRepository;
import com.ject.highfive.recruit.repository.RecruitPostRepository;
import com.ject.highfive.recruit.repository.RecruitPostSpecifications;
import java.time.Clock;
import java.time.LocalDate;
import java.util.Collection;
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

// 공고 목록(2.5), 상세(2.7), 팀 검색(2.6).
// 목록은 페이지마다 쿼리 최대 6번: 공고+공연, 개수, 장르(@BatchSize), 합류 팀 수, 찜 여부, 내가 대표자인 밴드 (JECT-302)
// 상세는 쿼리 최대 11번: 공고+공연, 팀 유형, 공연 장르, 참여 팀, 밴드, 밴드 장르, 팀원 수, 셋리스트, 찜 여부,
// 주최 대표자 확인, 주최 팀원 확인 (JECT-302)
// 팀 검색은 쿼리 4번: 밴드, 개수, 밴드 장르, 팀원 수
// 내 찜 목록은 페이지마다 최대 5번: 찜+공고+공연, 개수(페이지가 덜 차면 생략), 장르(@BatchSize),
// 합류 팀 수, 내가 대표자인 밴드
// open-in-view가 꺼져 있어 지연 로딩이 끝나도록 응답을 트랜잭션 안에서 만든다
@Service
@Transactional(readOnly = true)
@RequiredArgsConstructor
public class RecruitPostQueryService {

  // 같은 초에 만든 공고의 순서를 id로 고정한다
  private static final Sort LATEST = Sort.by(Sort.Order.desc("createdAt"), Sort.Order.desc("id"));

  private final RecruitPostRepository recruitPostRepository;
  private final ConcertTeamRepository concertTeamRepository;
  private final RecruitPostFavoriteRepository favoriteRepository;
  private final BandRepository bandRepository;
  private final BandGenreRepository bandGenreRepository;
  private final BandRegionDistrictRepository bandRegionDistrictRepository;
  private final BandMemberCounter bandMemberCounter;
  private final BandMemberRepository bandMemberRepository;
  private final ConcertPermissionChecker permissionChecker;
  private final SetlistItemRepository setlistItemRepository;
  private final Clock clock;

  public RecruitPostDetailResponse getDetail(Long recruitPostId, Long userId) {
    RecruitPost post =
        recruitPostRepository
            .findWithConcertByIdAndDeletedAtIsNullAndConcertDeletedAtIsNull(recruitPostId)
            .orElseThrow(() -> new BusinessException(RecruitErrorCode.RECRUIT_POST_NOT_FOUND));
    List<ConcertTeam> teams =
        concertTeamRepository.findLineup(post.getConcert().getId(), ConcertTeamStatus.JOINED);
    Map<Long, Band> bands =
        bandRepository
            .findAllByIdInAndStatus(
                teams.stream().map(ConcertTeam::getBandId).toList(), BandStatus.ACTIVE)
            .stream()
            .collect(Collectors.toMap(Band::getId, Function.identity()));
    List<Long> shownTeamIds =
        teams.stream()
            .filter(team -> bands.containsKey(team.getBandId()))
            .map(ConcertTeam::getId)
            .toList();
    Map<Long, List<SetlistItem>> setlists =
        setlistItemRepository
            .findByConcertTeamIdInOrderByConcertTeamIdAscPlayOrderAsc(shownTeamIds)
            .stream()
            .collect(Collectors.groupingBy(SetlistItem::getConcertTeamId));
    boolean favorite =
        favoriteRepository
            .findRecruitPostIdsByUserId(userId, List.of(recruitPostId))
            .contains(recruitPostId);
    Long hostBandId = post.getConcert().getHostBandId();
    boolean mine = userId != null && permissionChecker.isLeader(userId, hostBandId);
    // 대표자도 팀원이므로 대표자면 팀원 확인을 건너뛴다
    boolean hostMember =
        mine
            || (userId != null
                && bandMemberRepository.existsByBandIdAndUserIdAndStatusAndBandStatus(
                    hostBandId, userId, BandMemberStatus.ACTIVE, BandStatus.ACTIVE));
    return RecruitPostDetailResponse.from(
        post,
        teams,
        bands,
        genresByBandId(bands.keySet()),
        bandMemberCounter.countActiveMembers(bands.keySet()),
        setlists,
        favorite,
        mine,
        hostMember,
        LocalDate.now(clock));
  }

  public PageResponse<RecruitPostSummaryResponse> search(
      RecruitPostSearchRequest request, int page, int size, Long userId) {
    // 마감 숨기기 조건과 응답 status를 같은 날짜로 계산한다
    LocalDate today = LocalDate.now(clock);
    Page<RecruitPost> posts =
        recruitPostRepository.findAll(
            RecruitPostSpecifications.search(
                request.region(),
                request.genres(),
                request.careerLevels(),
                request.keyword(),
                request.hideClosed(),
                today),
            PageRequest.of(page - 1, size, LATEST));

    Map<Long, Integer> joinedTeamCounts = joinedTeamCounts(posts.getContent());
    Set<Long> favoritedPostIds = favoritedPostIds(userId, posts.getContent());
    Set<Long> myHostBandIds = leaderBandIds(userId, posts.getContent());
    return PageResponse.from(
        posts.map(
            post ->
                RecruitPostSummaryResponse.from(
                    post,
                    joinedTeamCounts.getOrDefault(post.getConcert().getId(), 0),
                    favoritedPostIds.contains(post.getId()),
                    myHostBandIds.contains(post.getConcert().getHostBandId()),
                    today)));
  }

  // 찜 목록이라 isFavorite는 항상 true. 마감된 공고도 남기고 status로 알린다
  public PageResponse<RecruitPostSummaryResponse> getMyFavorites(Long userId, int page, int size) {
    LocalDate today = LocalDate.now(clock);
    Page<RecruitPost> posts =
        favoriteRepository
            .findMyFavorites(userId, PageRequest.of(page - 1, size))
            .map(RecruitPostFavorite::getRecruitPost);
    Map<Long, Integer> joinedTeamCounts = joinedTeamCounts(posts.getContent());
    Set<Long> myHostBandIds = leaderBandIds(userId, posts.getContent());
    return PageResponse.from(
        posts.map(
            post ->
                RecruitPostSummaryResponse.from(
                    post,
                    joinedTeamCounts.getOrDefault(post.getConcert().getId(), 0),
                    true,
                    myHostBandIds.contains(post.getConcert().getHostBandId()),
                    today)));
  }

  public PageResponse<BandSummaryResponse> searchBands(
      BandSearchRequest request, int page, int size) {
    Page<Band> bands =
        bandRepository.findAll(
            BandSpecifications.search(
                request.keyword(),
                request.region(),
                request.districts(),
                request.genres(),
                request.careerLevels()),
            PageRequest.of(page - 1, size, LATEST));
    List<Long> bandIds = bands.getContent().stream().map(Band::getId).toList();
    Map<Long, List<BandGenre>> genres = genresByBandId(bandIds);
    Map<Long, List<BandRegionDistrict>> districts = districtsByBandId(bandIds);
    Map<Long, Integer> memberCounts = bandMemberCounter.countActiveMembers(bandIds);
    return PageResponse.from(
        bands.map(
            band ->
                BandSummaryResponse.from(
                    band,
                    genres.getOrDefault(band.getId(), List.of()),
                    districts.getOrDefault(band.getId(), List.of()),
                    memberCounts.getOrDefault(band.getId(), 0))));
  }

  // 장르는 고른 순서(id)대로
  private Map<Long, List<BandGenre>> genresByBandId(Collection<Long> bandIds) {
    if (bandIds.isEmpty()) {
      return Map.of();
    }
    return bandGenreRepository.findAllByBandIdInOrderByIdAsc(bandIds).stream()
        .collect(Collectors.groupingBy(genre -> genre.getBand().getId()));
  }

  // 활동 지역의 시·군·구는 고른 순서(id)대로
  private Map<Long, List<BandRegionDistrict>> districtsByBandId(Collection<Long> bandIds) {
    if (bandIds.isEmpty()) {
      return Map.of();
    }
    return bandRegionDistrictRepository.findAllByBandIdInOrderByIdAsc(bandIds).stream()
        .collect(Collectors.groupingBy(district -> district.getBand().getId()));
  }

  private Map<Long, Integer> joinedTeamCounts(List<RecruitPost> posts) {
    if (posts.isEmpty()) {
      return Map.of();
    }
    List<Long> concertIds = posts.stream().map(post -> post.getConcert().getId()).toList();
    return concertTeamRepository
        .countGuestTeamsByConcertIds(concertIds, ConcertTeamStatus.JOINED)
        .stream()
        .collect(
            Collectors.toMap(
                JoinedTeamCount::getConcertId, count -> count.getJoinedTeamCount().intValue()));
  }

  // 내가 대표자인 살아 있는 주최 밴드 id. 공고마다 묻지 않고 페이지당 한 번에 읽는다
  private Set<Long> leaderBandIds(Long userId, List<RecruitPost> posts) {
    if (userId == null || posts.isEmpty()) {
      return Set.of();
    }
    List<Long> hostBandIds =
        posts.stream().map(post -> post.getConcert().getHostBandId()).distinct().toList();
    return bandMemberRepository.findLeaderBandIds(
        userId, hostBandIds, BandRole.LEADER, BandMemberStatus.ACTIVE, BandStatus.ACTIVE);
  }

  private Set<Long> favoritedPostIds(Long userId, List<RecruitPost> posts) {
    if (posts.isEmpty()) {
      return Set.of();
    }
    return favoriteRepository.findRecruitPostIdsByUserId(
        userId, posts.stream().map(RecruitPost::getId).toList());
  }
}
