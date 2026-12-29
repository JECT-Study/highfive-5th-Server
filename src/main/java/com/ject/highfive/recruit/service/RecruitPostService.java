package com.ject.highfive.recruit.service;

import com.ject.highfive.concert.entity.Concert;
import com.ject.highfive.concert.exception.ConcertErrorCode;
import com.ject.highfive.concert.repository.ConcertRepository;
import com.ject.highfive.concert.service.ConcertPermissionChecker;
import com.ject.highfive.global.exception.BusinessException;
import com.ject.highfive.moderation.service.BannedWordChecker;
import com.ject.highfive.recruit.dto.RecruitPostCreateResponse;
import com.ject.highfive.recruit.dto.RecruitPostRequest;
import com.ject.highfive.recruit.entity.RecruitPost;
import com.ject.highfive.recruit.exception.RecruitErrorCode;
import com.ject.highfive.recruit.repository.RecruitPostRepository;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

// 작성 검사 순서: 마감일이 오늘 이전(400) → 공연 존재(404) → 주최 대표자(403) → 지난 공연(400)
//   → 공연 날짜보다 늦은 마감일(400) → 중복(409) → 금지어(400)
// 수정 검사 순서: 마감일이 오늘 이전(400) → 공고 존재(404) → 주최 대표자(403) → 이미 마감(409)
//   → 공연 날짜보다 늦은 마감일(400) → 금지어(400)
// 권한은 공고 → 공연 → hostBandId를 읽어야 알 수 있어 존재 확인 뒤에 둔다
@Service
@Transactional
@RequiredArgsConstructor
public class RecruitPostService {

  private final RecruitPostRepository recruitPostRepository;
  private final ConcertRepository concertRepository;
  private final ConcertPermissionChecker concertPermissionChecker;
  private final BannedWordChecker bannedWordChecker;
  private final Clock clock;

  public RecruitPostCreateResponse create(Long concertId, Long userId, RecruitPostRequest request) {
    validateDeadlineNotPast(request.deadline());
    Concert concert =
        concertRepository
            .findByIdAndDeletedAtIsNull(concertId)
            .orElseThrow(() -> new BusinessException(ConcertErrorCode.CONCERT_NOT_FOUND));
    concertPermissionChecker.checkLeader(userId, concert.getHostBandId());
    validateConcertNotPerformed(concert);
    validateDeadlineNotAfterPerformDate(request.deadline(), concert);
    if (recruitPostRepository.existsByConcertIdAndDeletedAtIsNull(concertId)) {
      throw new BusinessException(RecruitErrorCode.RECRUIT_POST_ALREADY_EXISTS);
    }
    bannedWordChecker.check(request.description());

    RecruitPost recruitPost = request.toEntity(concert, userId);
    return RecruitPostCreateResponse.from(recruitPostRepository.save(recruitPost));
  }

  public void update(Long recruitPostId, Long userId, RecruitPostRequest request) {
    validateDeadlineNotPast(request.deadline());
    RecruitPost post = findPost(recruitPostId);
    concertPermissionChecker.checkLeader(userId, post.getConcert().getHostBandId());
    // 기한이 지난 공고의 마감일을 미래로 바꾸면 다시 열기가 되는데, 다시 여는 기능은 없다.
    // 공연이 지난 공고도 마감일 ≤ 공연 날짜라 이미 마감이므로 여기서 걸린다
    validateNotClosed(post);
    validateDeadlineNotAfterPerformDate(request.deadline(), post.getConcert());
    bannedWordChecker.check(request.description());

    request.applyTo(post);
  }

  public void close(Long recruitPostId, Long userId) {
    RecruitPost post = findPost(recruitPostId);
    concertPermissionChecker.checkLeader(userId, post.getConcert().getHostBandId());
    validateNotClosed(post);

    post.close();
  }

  // 마감된 공고도 지울 수 있다
  public void delete(Long recruitPostId, Long userId) {
    RecruitPost post = findPost(recruitPostId);
    concertPermissionChecker.checkLeader(userId, post.getConcert().getHostBandId());

    post.delete(LocalDateTime.now(clock));
  }

  // 공고뿐 아니라 공연이 삭제됐어도 없는 공고로 본다 (상세 조회와 같은 기준)
  private RecruitPost findPost(Long recruitPostId) {
    RecruitPost post =
        recruitPostRepository
            .findByIdAndDeletedAtIsNull(recruitPostId)
            .orElseThrow(() -> new BusinessException(RecruitErrorCode.RECRUIT_POST_NOT_FOUND));
    if (post.getConcert().getDeletedAt() != null) {
      throw new BusinessException(RecruitErrorCode.RECRUIT_POST_NOT_FOUND);
    }
    return post;
  }

  // 직접 마감과 기한 마감을 모두 본다 (의사결정 D10)
  private void validateNotClosed(RecruitPost post) {
    if (post.isClosed(LocalDate.now(clock))) {
      throw new BusinessException(RecruitErrorCode.RECRUIT_POST_ALREADY_CLOSED);
    }
  }

  private void validateDeadlineNotPast(LocalDate deadline) {
    if (deadline.isBefore(LocalDate.now(clock))) {
      throw new BusinessException(RecruitErrorCode.DEADLINE_BEFORE_TODAY);
    }
  }

  // 공연 날짜가 미정이면 건너뛴다. 공연 당일은 허용
  private void validateConcertNotPerformed(Concert concert) {
    LocalDate performDate = concert.getPerformDate();
    if (performDate != null && performDate.isBefore(LocalDate.now(clock))) {
      throw new BusinessException(RecruitErrorCode.CONCERT_ALREADY_PERFORMED);
    }
  }

  // 공연 날짜가 미정이면 비교하지 않는다. 같은 날은 허용
  private void validateDeadlineNotAfterPerformDate(LocalDate deadline, Concert concert) {
    LocalDate performDate = concert.getPerformDate();
    if (performDate != null && deadline.isAfter(performDate)) {
      throw new BusinessException(RecruitErrorCode.DEADLINE_AFTER_PERFORM_DATE);
    }
  }
}
