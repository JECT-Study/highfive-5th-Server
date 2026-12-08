package com.ject.highfive.concert.service;

import com.ject.highfive.band.entity.Band;
import com.ject.highfive.band.entity.BandGenre;
import com.ject.highfive.band.entity.BandStatus;
import com.ject.highfive.band.repository.BandGenreRepository;
import com.ject.highfive.band.repository.BandRepository;
import com.ject.highfive.band.service.BandMemberCounter;
import com.ject.highfive.concert.dto.ConcertDetailResponse;
import com.ject.highfive.concert.dto.LineupResponse;
import com.ject.highfive.concert.entity.Concert;
import com.ject.highfive.concert.entity.ConcertTeam;
import com.ject.highfive.concert.entity.ConcertTeamStatus;
import com.ject.highfive.concert.entity.SetlistItem;
import com.ject.highfive.concert.exception.ConcertErrorCode;
import com.ject.highfive.concert.repository.ConcertRepository;
import com.ject.highfive.concert.repository.ConcertTeamRepository;
import com.ject.highfive.concert.repository.SetlistItemRepository;
import com.ject.highfive.global.exception.BusinessException;
import com.ject.highfive.recruit.entity.RecruitPost;
import com.ject.highfive.recruit.repository.RecruitPostRepository;
import java.time.Clock;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

// 검사 순서: 공연 존재(404) → 참여 팀 멤버(403)
// 클래스 전체가 읽기 전용이라 ConcertService(쓰기)와 나눈다. 장르 지연 로딩도 이 트랜잭션 안에서 끝난다
@Service
@Transactional(readOnly = true)
@RequiredArgsConstructor
public class ConcertQueryService {

  private final ConcertRepository concertRepository;
  private final ConcertTeamRepository concertTeamRepository;
  private final RecruitPostRepository recruitPostRepository;
  private final ConcertPermissionChecker concertPermissionChecker;
  private final BandRepository bandRepository;
  private final BandGenreRepository bandGenreRepository;
  private final BandMemberCounter bandMemberCounter;
  private final SetlistItemRepository setlistItemRepository;
  private final Clock clock;

  public ConcertDetailResponse getDetail(Long concertId, Long userId) {
    Concert concert =
        concertRepository
            .findWithoutLockByIdAndDeletedAtIsNull(concertId)
            .orElseThrow(() -> new BusinessException(ConcertErrorCode.CONCERT_NOT_FOUND));
    List<Long> myBandIds =
        concertPermissionChecker.checkParticipant(concertId, userId).stream().sorted().toList();
    RecruitPost post =
        recruitPostRepository.findByConcertIdAndDeletedAtIsNull(concertId).orElse(null);
    int joinedTeamCount =
        (int)
            concertTeamRepository.countByConcertIdAndStatusAndBandIdNot(
                concertId, ConcertTeamStatus.JOINED, concert.getHostBandId());
    // 주최 밴드도 참여 팀이라 주최 대표자는 isTeamLeader도 true다. 공연이 끝나도 역할대로 준다
    ConcertDetailResponse.MyPermissions myPermissions =
        new ConcertDetailResponse.MyPermissions(
            concertPermissionChecker.isLeader(userId, concert.getHostBandId()),
            myBandIds.stream()
                .anyMatch(bandId -> concertPermissionChecker.isLeader(userId, bandId)));
    return ConcertDetailResponse.from(
        concert, myBandIds, myPermissions, post, joinedTeamCount, LocalDate.now(clock));
  }

  // 쿼리는 정상 경로에서 8번 고정이다(공연 1, 멤버 확인 2, 팀 1, 밴드 1, 장르 1, 팀원 수 1, 곡 1).
  // 팀·밴드가 없어도 빈 목록으로 그대로 보낸다
  public LineupResponse getLineup(Long concertId, Long userId) {
    Concert concert =
        concertRepository
            .findWithoutLockByIdAndDeletedAtIsNull(concertId)
            .orElseThrow(() -> new BusinessException(ConcertErrorCode.CONCERT_NOT_FOUND));
    concertPermissionChecker.checkParticipant(concertId, userId);
    List<ConcertTeam> teams = concertTeamRepository.findLineup(concertId, ConcertTeamStatus.JOINED);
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
    return LineupResponse.from(
        concert,
        teams,
        bands,
        genresByBandId(bands.keySet()),
        bandMemberCounter.countActiveMembers(bands.keySet()),
        setlists);
  }

  // 장르는 고른 순서(id)대로. RecruitPostQueryService와 같은 방식이고, 빈 목록이어도 건너뛰지 않는다
  private Map<Long, List<BandGenre>> genresByBandId(Collection<Long> bandIds) {
    return bandGenreRepository.findAllByBandIdInOrderByIdAsc(bandIds).stream()
        .collect(Collectors.groupingBy(genre -> genre.getBand().getId()));
  }
}
