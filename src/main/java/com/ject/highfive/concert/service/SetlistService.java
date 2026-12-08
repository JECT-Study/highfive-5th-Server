package com.ject.highfive.concert.service;

import com.ject.highfive.band.entity.Band;
import com.ject.highfive.band.entity.BandStatus;
import com.ject.highfive.band.repository.BandGenreRepository;
import com.ject.highfive.band.repository.BandRepository;
import com.ject.highfive.band.service.BandMemberCounter;
import com.ject.highfive.concert.dto.SetlistResponse;
import com.ject.highfive.concert.dto.SetlistSaveRequest;
import com.ject.highfive.concert.dto.SetlistSongRequest;
import com.ject.highfive.concert.entity.Concert;
import com.ject.highfive.concert.entity.ConcertTeam;
import com.ject.highfive.concert.entity.ConcertTeamStatus;
import com.ject.highfive.concert.exception.ConcertErrorCode;
import com.ject.highfive.concert.repository.ConcertRepository;
import com.ject.highfive.concert.repository.ConcertTeamRepository;
import com.ject.highfive.concert.repository.SetlistItemRepository;
import com.ject.highfive.global.exception.AuthErrorCode;
import com.ject.highfive.global.exception.BusinessException;
import java.time.Clock;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;
import java.util.stream.IntStream;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

// 조회 검사 순서: 공연 존재(404 CONCERT_001) → 참여 팀 멤버(403) → 그 밴드가 참여 중인 팀(404 CONCERT_007).
// 저장 검사 순서: 공연 존재 → 팀 락(404 CONCERT_007) → 그 밴드의 멤버(403) → 끝난 공연(409 CONCERT_016).
// 끝난 공연의 셋리스트는 읽기만 된다. 멤버 확인을 먼저 해 멤버가 아닌 사람이 공연이 끝났는지를 알아내지 못하게 한다
@Service
@RequiredArgsConstructor
public class SetlistService {

  private final ConcertRepository concertRepository;
  private final ConcertTeamRepository concertTeamRepository;
  private final ConcertPermissionChecker concertPermissionChecker;
  private final BandRepository bandRepository;
  private final BandGenreRepository bandGenreRepository;
  private final BandMemberCounter bandMemberCounter;
  private final SetlistItemRepository setlistItemRepository;
  private final Clock clock;

  // 쿼리: 공연, 멤버 확인 2, 팀, 밴드, 장르, 팀원 수, 곡 각 1번
  @Transactional(readOnly = true)
  public SetlistResponse get(Long concertId, Long bandId, Long userId) {
    Concert concert = findConcert(concertId);
    Set<Long> myBandIds = concertPermissionChecker.checkParticipant(concertId, userId);
    ConcertTeam team =
        concertTeamRepository
            .findByConcertIdAndBandIdAndStatus(concertId, bandId, ConcertTeamStatus.JOINED)
            .orElseThrow(() -> new BusinessException(ConcertErrorCode.TEAM_NOT_PARTICIPATING));
    // 삭제된 밴드의 팀은 라인업에서도 빠지므로 참여 중이 아닌 것으로 본다
    Band band =
        bandRepository.findAllByIdInAndStatus(List.of(bandId), BandStatus.ACTIVE).stream()
            .findFirst()
            .orElseThrow(() -> new BusinessException(ConcertErrorCode.TEAM_NOT_PARTICIPATING));
    // 끝난 공연은 내 밴드여도 고칠 수 없다. 앱이 이 값으로 편집 버튼을 숨긴다
    boolean canEdit = myBandIds.contains(bandId) && !concert.hasEnded(LocalDate.now(clock));
    return SetlistResponse.from(
        bandId.equals(concert.getHostBandId()),
        canEdit,
        band,
        bandGenreRepository.findAllByBandIdInOrderByIdAsc(List.of(bandId)),
        bandMemberCounter.countActiveMembers(Set.of(bandId)).getOrDefault(bandId, 0),
        setlistItemRepository.findByConcertTeamIdOrderByPlayOrderAsc(team.getId()));
  }

  // 팀 행을 잠가 같은 팀의 동시 저장을 차례로 처리한다(나중 저장이 남는다). 다른 팀은 막지 않는다.
  // 개수·형식은 요청 검증이 이미 막았다
  // READ_COMMITTED: 기본(REPEATABLE READ)은 첫 읽기 시점의 스냅샷을 봐서 팀 락을 기다린 뒤에도 앞 저장이 넣은 곡을 못 보고,
  // 범위 삭제의 갭 락 때문에 다른 팀의 첫 저장과 교착이 난다
  @Transactional(isolation = Isolation.READ_COMMITTED)
  public void replace(Long concertId, Long bandId, Long userId, SetlistSaveRequest request) {
    Concert concert = findConcert(concertId);
    ConcertTeam team =
        concertTeamRepository
            .findForUpdateJoined(concertId, bandId)
            .orElseThrow(() -> new BusinessException(ConcertErrorCode.TEAM_NOT_PARTICIPATING));
    if (!concertPermissionChecker.participantBandIds(concertId, userId).contains(bandId)) {
      throw new BusinessException(AuthErrorCode.FORBIDDEN);
    }
    if (concert.hasEnded(LocalDate.now(clock))) {
      throw new BusinessException(ConcertErrorCode.SETLIST_CONCERT_ENDED);
    }
    setlistItemRepository.deleteAllByTeamId(team.getId());
    List<SetlistSongRequest> songs = request.songs();
    setlistItemRepository.saveAll(
        IntStream.range(0, songs.size())
            .mapToObj(i -> songs.get(i).toEntity(team.getId(), i + 1))
            .toList());
  }

  private Concert findConcert(Long concertId) {
    return concertRepository
        .findWithoutLockByIdAndDeletedAtIsNull(concertId)
        .orElseThrow(() -> new BusinessException(ConcertErrorCode.CONCERT_NOT_FOUND));
  }
}
