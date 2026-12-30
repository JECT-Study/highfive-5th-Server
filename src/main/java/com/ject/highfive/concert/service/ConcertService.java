package com.ject.highfive.concert.service;

import com.ject.highfive.band.entity.Band;
import com.ject.highfive.band.entity.BandStatus;
import com.ject.highfive.band.repository.BandRepository;
import com.ject.highfive.concert.dto.ConcertCreateRequest;
import com.ject.highfive.concert.dto.ConcertCreateResponse;
import com.ject.highfive.concert.dto.ConcertUpdateRequest;
import com.ject.highfive.concert.dto.LineupReorderRequest;
import com.ject.highfive.concert.entity.Concert;
import com.ject.highfive.concert.entity.ConcertStatus;
import com.ject.highfive.concert.entity.ConcertTeam;
import com.ject.highfive.concert.entity.ConcertTeamStatus;
import com.ject.highfive.concert.exception.ConcertErrorCode;
import com.ject.highfive.concert.repository.ConcertRepository;
import com.ject.highfive.concert.repository.ConcertTeamRepository;
import com.ject.highfive.global.exception.BusinessException;
import com.ject.highfive.global.exception.CommonErrorCode;
import com.ject.highfive.moderation.service.BannedWordChecker;
import com.ject.highfive.recruit.repository.RecruitPostRepository;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

// 생성 검사 순서: 시작·종료 시간 짝(400) → 공연 날짜(400) → 요청한 밴드의 대표자(403) → 제목 금지어(400)
// 수정 검사 순서: 시간 짝(400) → 공연 존재(404) → 참여 팀 멤버(403) → 끝난 공연(409) → 버전(409)
//   → 바꾼 날짜가 과거(400)
//   → 공고 마감일보다 이른 날짜(400) → 합류 팀 수(409) → 제목 금지어(400)
// 라인업 순서 변경 검사 순서: 공연 존재(404) → 참여 팀 멤버(403) → 끝난 공연(409) → 같은 밴드 중복(400)
//   → 참여 중인 밴드와 일치(409)
@Service
@Transactional
@RequiredArgsConstructor
public class ConcertService {

  private static final int HOST_LINEUP_ORDER = 1;

  private final ConcertRepository concertRepository;
  private final ConcertTeamRepository concertTeamRepository;
  private final RecruitPostRepository recruitPostRepository;
  private final BandRepository bandRepository;
  private final ConcertPermissionChecker concertPermissionChecker;
  private final BannedWordChecker bannedWordChecker;
  private final Clock clock;
  private final ApplicationEventPublisher eventPublisher;

  public ConcertCreateResponse create(Long userId, ConcertCreateRequest request) {
    validatePerformTime(request.startTime(), request.endTime());
    validatePerformDateNotPast(request.performDate());
    concertPermissionChecker.checkLeader(userId, request.bandId());
    bannedWordChecker.check(request.title());

    Concert concert = concertRepository.save(request.toEntity(userId));
    // 주최 밴드도 참여 팀이다. 공연만 생기고 주최 팀이 빠지지 않도록 같은 트랜잭션에서 저장한다
    concertTeamRepository.save(
        ConcertTeam.builder()
            .concert(concert)
            .bandId(request.bandId())
            .lineupOrder(HOST_LINEUP_ORDER)
            .build());
    return ConcertCreateResponse.from(concert);
  }

  public void update(Long concertId, Long userId, ConcertUpdateRequest request) {
    validatePerformTime(request.startTime(), request.endTime());
    Concert concert =
        concertRepository
            .findByIdAndDeletedAtIsNull(concertId)
            .orElseThrow(() -> new BusinessException(ConcertErrorCode.CONCERT_NOT_FOUND));
    concertPermissionChecker.checkParticipant(concertId, userId);
    concert.checkNotEnded(LocalDate.now(clock));
    // 수정 화면을 연 뒤 다른 멤버가 먼저 고쳤으면 옛 화면 값으로 덮어쓰지 않는다 (의사결정 D12)
    if (!request.version().equals(concert.getVersion())) {
      throw new BusinessException(ConcertErrorCode.CONCERT_MODIFIED_BY_OTHER);
    }
    // PUT은 기존 날짜를 다시 보낸다. 날짜가 미정이거나 오늘인 공연도 있으므로 바꿀 때만 과거인지 본다
    if (!Objects.equals(request.performDate(), concert.getPerformDate())) {
      validatePerformDateNotPast(request.performDate());
    }
    validatePerformDateNotBeforeRecruitDeadline(concertId, request.performDate());
    validateRecruitTeamCountNotBelowJoined(concert, request.recruitTeamCount());
    bannedWordChecker.check(request.title());

    List<Object> scheduleAndPlace = scheduleAndPlace(concert);
    Integer rentalFee = concert.getRentalFee();
    request.applyTo(concert, userId);
    // 기획 기준: 날짜·시간·장소·대관비가 바뀌었을 때만 알린다. 제목·장르 등만 고치면 알리지 않는다
    boolean scheduleOrPlaceChanged = !scheduleAndPlace.equals(scheduleAndPlace(concert));
    if (scheduleOrPlaceChanged || !Objects.equals(rentalFee, concert.getRentalFee())) {
      eventPublisher.publishEvent(
          new ConcertInfoUpdatedEvent(concertId, userId, scheduleOrPlaceChanged));
    }
  }

  // 신청자에게 다시 알려야 하는 값: 날짜·시작/종료 시간·지역·장소명·주소
  private static List<Object> scheduleAndPlace(Concert concert) {
    return Arrays.asList(
        concert.getPerformDate(),
        concert.getStartTime(),
        concert.getEndTime(),
        concert.getRegion(),
        concert.getPlace(),
        concert.getAddress());
  }

  public void reorderLineup(Long concertId, Long userId, LineupReorderRequest request) {
    // 잠금은 팀 합류(accept)·공연 수정과 차례로 처리하려는 것이다 (의사결정 D12)
    Concert concert =
        concertRepository
            .findByIdAndDeletedAtIsNull(concertId)
            .orElseThrow(() -> new BusinessException(ConcertErrorCode.CONCERT_NOT_FOUND));
    concertPermissionChecker.checkParticipant(concertId, userId);
    concert.checkNotEnded(LocalDate.now(clock));

    List<Long> bandIds = request.bandIds();
    Set<Long> requested = new HashSet<>(bandIds);
    if (requested.size() != bandIds.size()) {
      throw new BusinessException(CommonErrorCode.INVALID_INPUT);
    }

    // 라인업 조회(1.4)가 보여 주는 팀과 같은 기준이다. 삭제된 밴드의 팀은 앱이 모르므로 비교와 번호에서 뺀다
    List<ConcertTeam> teams = concertTeamRepository.findLineup(concertId, ConcertTeamStatus.JOINED);
    Set<Long> activeBandIds =
        bandRepository
            .findAllByIdInAndStatus(
                teams.stream().map(ConcertTeam::getBandId).toList(), BandStatus.ACTIVE)
            .stream()
            .map(Band::getId)
            .collect(Collectors.toSet());
    Map<Long, ConcertTeam> activeTeams =
        teams.stream()
            .filter(team -> activeBandIds.contains(team.getBandId()))
            .collect(Collectors.toMap(ConcertTeam::getBandId, Function.identity()));
    if (!requested.equals(activeTeams.keySet())) {
      throw new BusinessException(ConcertErrorCode.LINEUP_CHANGED);
    }

    for (int i = 0; i < bandIds.size(); i++) {
      activeTeams.get(bandIds.get(i)).changeLineupOrder(i + 1);
    }
  }

  public void removeTeam(Long concertId, Long bandId, Long userId) {
    // 공연 행 락은 팀 합류·공연 수정·라인업 변경과 차례로 처리하려는 것이다 (의사결정 D12)
    Concert concert =
        concertRepository
            .findByIdAndDeletedAtIsNull(concertId)
            .orElseThrow(() -> new BusinessException(ConcertErrorCode.CONCERT_NOT_FOUND));
    concertPermissionChecker.checkLeader(userId, concert.getHostBandId());
    concert.checkNotEnded(LocalDate.now(clock));
    if (bandId.equals(concert.getHostBandId())) {
      throw new BusinessException(ConcertErrorCode.HOST_TEAM_NOT_REMOVABLE);
    }
    // 합류 팀 수와 공연 채팅방 참여 밴드는 JOINED 팀을 다시 세어 구하므로 상태만 바꾸면 된다
    concertTeamRepository
        .findByConcertIdAndBandIdAndStatus(concertId, bandId, ConcertTeamStatus.JOINED)
        .orElseThrow(() -> new BusinessException(ConcertErrorCode.TEAM_NOT_PARTICIPATING))
        .kick();
    eventPublisher.publishEvent(new ConcertTeamRemovedEvent(concertId, bandId, userId));
  }

  public void delete(Long concertId, Long userId) {
    // 공연 행 락은 티켓 신청 페이지 생성(판매 시작)·공연 수정과 차례로 처리하려는 것이다 (의사결정 D12)
    Concert concert =
        concertRepository
            .findByIdAndDeletedAtIsNull(concertId)
            .orElseThrow(() -> new BusinessException(ConcertErrorCode.CONCERT_NOT_FOUND));
    concertPermissionChecker.checkLeader(userId, concert.getHostBandId());
    // 공연 status만 본다. 삭제 가능 구간(Figma 5단계)이 확정되면 여기를 고친다
    if (concert.getStatus() != ConcertStatus.PREPARING) {
      throw new BusinessException(ConcertErrorCode.SELLING_CONCERT_NOT_DELETABLE);
    }
    concert.delete(LocalDateTime.now(clock));
    eventPublisher.publishEvent(new ConcertDeletedEvent(concertId, concert.getTitle(), userId));
  }

  // 둘 다 있거나 둘 다 미정. 종료가 시작보다 이른지는 보지 않는다 (자정을 넘기는 공연)
  private void validatePerformTime(LocalTime startTime, LocalTime endTime) {
    if ((startTime == null) != (endTime == null)) {
      throw new BusinessException(ConcertErrorCode.PERFORM_TIME_INCOMPLETE);
    }
  }

  private void validatePerformDateNotPast(LocalDate performDate) {
    if (performDate != null && performDate.isBefore(LocalDate.now(clock))) {
      throw new BusinessException(ConcertErrorCode.PERFORM_DATE_BEFORE_TODAY);
    }
  }

  // 날짜가 미정이거나 공고가 없거나(삭제 포함) 이미 마감됐으면 보지 않는다.
  // 마감된 공고의 마감일 때문에 공연 날짜를 못 옮기면 안 된다. 같은 날은 허용.
  // 공고를 잠그고 읽어야 동시에 온 공고 수정(RECRUIT_005 검사)이 끝난 뒤의 마감일로 비교한다
  private void validatePerformDateNotBeforeRecruitDeadline(Long concertId, LocalDate performDate) {
    if (performDate == null) {
      return;
    }
    boolean beforeDeadline =
        recruitPostRepository
            .findForUpdateByConcertIdAndDeletedAtIsNull(concertId)
            .filter(post -> !post.isClosed(LocalDate.now(clock)))
            .filter(post -> post.getDeadline().isAfter(performDate))
            .isPresent();
    if (beforeDeadline) {
      throw new BusinessException(ConcertErrorCode.PERFORM_DATE_BEFORE_RECRUIT_DEADLINE);
    }
  }

  // recruitTeamCount는 주최 팀을 빼고 세므로 합류 수에서도 주최 팀을 뺀다. 같으면 허용
  private void validateRecruitTeamCountNotBelowJoined(Concert concert, int recruitTeamCount) {
    long joinedGuestTeams =
        concertTeamRepository.countByConcertIdAndStatusAndBandIdNot(
            concert.getId(), ConcertTeamStatus.JOINED, concert.getHostBandId());
    if (recruitTeamCount < joinedGuestTeams) {
      throw new BusinessException(ConcertErrorCode.RECRUIT_TEAM_COUNT_BELOW_JOINED);
    }
  }
}
