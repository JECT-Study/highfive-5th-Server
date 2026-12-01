package com.ject.highfive.concert.service;

import com.ject.highfive.concert.dto.ConcertDetailResponse;
import com.ject.highfive.concert.entity.Concert;
import com.ject.highfive.concert.entity.ConcertTeamStatus;
import com.ject.highfive.concert.exception.ConcertErrorCode;
import com.ject.highfive.concert.repository.ConcertRepository;
import com.ject.highfive.concert.repository.ConcertTeamRepository;
import com.ject.highfive.global.exception.BusinessException;
import com.ject.highfive.recruit.entity.RecruitPost;
import com.ject.highfive.recruit.repository.RecruitPostRepository;
import java.time.Clock;
import java.time.LocalDate;
import java.util.List;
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
  private final TempPermissionChecker tempPermissionChecker;
  private final Clock clock;

  public ConcertDetailResponse getDetail(Long concertId, Long userId) {
    Concert concert =
        concertRepository
            .findWithoutLockByIdAndDeletedAtIsNull(concertId)
            .orElseThrow(() -> new BusinessException(ConcertErrorCode.CONCERT_NOT_FOUND));
    List<Long> myBandIds =
        tempPermissionChecker.findParticipantBandIds(concertId, userId).stream().sorted().toList();
    RecruitPost post =
        recruitPostRepository.findByConcertIdAndDeletedAtIsNull(concertId).orElse(null);
    int joinedTeamCount =
        (int)
            concertTeamRepository.countByConcertIdAndStatusAndBandIdNot(
                concertId, ConcertTeamStatus.JOINED, concert.getHostBandId());
    return ConcertDetailResponse.from(
        concert, myBandIds, post, joinedTeamCount, LocalDate.now(clock));
  }
}
