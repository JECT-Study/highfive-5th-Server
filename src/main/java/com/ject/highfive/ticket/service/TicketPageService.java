package com.ject.highfive.ticket.service;

import com.ject.highfive.booking.entity.BookingStatus;
import com.ject.highfive.booking.repository.BookingRepository;
import com.ject.highfive.concert.entity.Concert;
import com.ject.highfive.concert.exception.ConcertErrorCode;
import com.ject.highfive.concert.repository.ConcertRepository;
import com.ject.highfive.concert.service.ConcertPermissionChecker;
import com.ject.highfive.global.exception.BusinessException;
import com.ject.highfive.ticket.dto.AccountOwnerCandidatesResponse;
import com.ject.highfive.ticket.dto.AccountOwnerChangeRequest;
import com.ject.highfive.ticket.dto.AccountOwnerResponse;
import com.ject.highfive.ticket.dto.TicketPageCreateRequest;
import com.ject.highfive.ticket.dto.TicketPageCreateResponse;
import com.ject.highfive.ticket.dto.TicketPageResponse;
import com.ject.highfive.ticket.entity.TicketPage;
import com.ject.highfive.ticket.entity.TicketPageStatus;
import com.ject.highfive.ticket.event.AccountOwnerChangedEvent;
import com.ject.highfive.ticket.exception.TicketErrorCode;
import com.ject.highfive.ticket.repository.TicketPageRepository;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

// 생성 검사 순서: 문의 채널(400) → 공연 존재(404) → 주최 대표자(403) → 이미 있으면 기존 페이지(200)
//   → 공연 일정 미정(400) → 이미 시작(400) → 취소 마감 범위(400)
@Service
@Transactional
@RequiredArgsConstructor
public class TicketPageService {

  private final TicketPageRepository ticketPageRepository;
  private final ConcertRepository concertRepository;
  private final ConcertPermissionChecker concertPermissionChecker;
  private final ConcertSnapshotMapper concertSnapshotMapper;
  private final Clock clock;
  private final AccountOwnerReader accountOwnerReader;
  private final BookingRepository bookingRepository;
  private final ApplicationEventPublisher eventPublisher;

  public TicketPageCreateResponse create(
      Long concertId, Long userId, TicketPageCreateRequest request) {
    if (!request.hasContact()) {
      throw new BusinessException(TicketErrorCode.CONTACT_REQUIRED);
    }
    // 공연 행에 락을 건다. 같은 공연에 동시에 만들어도 차례로 처리되어 페이지는 하나만 생긴다
    Concert concert =
        concertRepository
            .findByIdAndDeletedAtIsNull(concertId)
            .orElseThrow(() -> new BusinessException(ConcertErrorCode.CONCERT_NOT_FOUND));
    concertPermissionChecker.checkLeader(userId, concert.getHostBandId());

    // 공연 하나에 페이지 하나. 이미 있으면 기존 페이지로 보낸다 (#31, #33)
    Optional<TicketPage> existing =
        ticketPageRepository.findByConcertIdAndDeactivatedAtIsNull(concertId);
    if (existing.isPresent()) {
      return TicketPageCreateResponse.existing(existing.get());
    }
    return TicketPageCreateResponse.created(createPage(concert, userId, request));
  }

  // 마감한 페이지를 지우고 새 정보로 다시 만든다 (#34). 이전 링크와 이전 신청은 새 페이지와 이어지지 않는다.
  // 공연 정보 스냅샷도 이때 다시 찍는다
  public TicketPageCreateResponse recreate(
      Long concertId, Long userId, TicketPageCreateRequest request) {
    if (!request.hasContact()) {
      throw new BusinessException(TicketErrorCode.CONTACT_REQUIRED);
    }
    Concert concert =
        concertRepository
            .findByIdAndDeletedAtIsNull(concertId)
            .orElseThrow(() -> new BusinessException(ConcertErrorCode.CONCERT_NOT_FOUND));
    concertPermissionChecker.checkLeader(userId, concert.getHostBandId());
    TicketPage old = activePage(concertId);
    requireStatus(old, TicketPageStatus.CLOSED);

    old.deactivate(LocalDateTime.now(clock));
    return TicketPageCreateResponse.created(createPage(concert, userId, request));
  }

  private TicketPage createPage(Concert concert, Long userId, TicketPageCreateRequest request) {
    LocalDateTime performStartAt = concert.performStartAt();
    if (performStartAt == null) {
      throw new BusinessException(TicketErrorCode.PERFORM_SCHEDULE_REQUIRED);
    }
    LocalDateTime now = LocalDateTime.now(clock);
    if (!now.isBefore(performStartAt)) {
      throw new BusinessException(TicketErrorCode.PERFORM_ALREADY_STARTED);
    }
    LocalDateTime cancelDeadline =
        resolveCancelDeadline(request.cancelDeadline(), performStartAt, now);

    TicketPage page =
        ticketPageRepository.save(
            request.toEntity(
                concert.getId(),
                newSlug(),
                cancelDeadline,
                concertSnapshotMapper.write(concert),
                userId));
    concert.startSelling();
    return page;
  }

  @Transactional(readOnly = true)
  public TicketPageResponse get(Long concertId, Long userId) {
    Concert concert =
        concertRepository
            .findWithoutLockByIdAndDeletedAtIsNull(concertId)
            .orElseThrow(() -> new BusinessException(ConcertErrorCode.CONCERT_NOT_FOUND));
    // 보기는 참여 팀 멤버 모두 (#34)
    concertPermissionChecker.checkParticipant(concertId, userId);
    TicketPage page = activePage(concertId);
    Long ownerUserId = accountOwnerReader.resolveOwnerUserId(page, concert.getHostBandId());
    long appliedCount = bookingRepository.sumQuantityExcept(page.getId(), BookingStatus.CANCELED);
    long paidCount =
        bookingRepository.sumQuantityByStatusIn(
            page.getId(), List.of(BookingStatus.PAID, BookingStatus.ENTERED));
    return TicketPageResponse.of(
        page,
        concertSnapshotMapper.read(page.getConcertSnapshot()),
        LocalDateTime.now(clock),
        concertPermissionChecker.isLeader(userId, concert.getHostBandId()),
        accountOwnerReader.summary(concertId, ownerUserId),
        (int) appliedCount,
        (int) paidCount);
  }

  // 기본값은 공연 시작. 공연 시작 이후나 지난 시각은 고를 수 없다 (#32)
  private LocalDateTime resolveCancelDeadline(
      LocalDateTime requested, LocalDateTime performStartAt, LocalDateTime now) {
    if (requested == null) {
      return performStartAt;
    }
    if (requested.isAfter(performStartAt)) {
      throw new BusinessException(TicketErrorCode.CANCEL_DEADLINE_AFTER_PERFORM_START);
    }
    if (!requested.isAfter(now)) {
      throw new BusinessException(TicketErrorCode.CANCEL_DEADLINE_PAST);
    }
    return requested;
  }

  // 계좌 주인 변경 시트는 주최 대표자만 연다 (#44)
  @Transactional(readOnly = true)
  public AccountOwnerCandidatesResponse getAccountOwnerCandidates(Long concertId, Long userId) {
    Concert concert =
        concertRepository
            .findWithoutLockByIdAndDeletedAtIsNull(concertId)
            .orElseThrow(() -> new BusinessException(ConcertErrorCode.CONCERT_NOT_FOUND));
    concertPermissionChecker.checkLeader(userId, concert.getHostBandId());
    TicketPage page = activePage(concertId);
    return accountOwnerReader.candidates(
        concertId, accountOwnerReader.resolveOwnerUserId(page, concert.getHostBandId()));
  }

  // 계좌 주인 지정은 주최 대표자만, 참여 팀 멤버 중 1명 (#44). 다른 팀 멤버도 고를 수 있다
  public AccountOwnerResponse changeAccountOwner(
      Long concertId, Long userId, AccountOwnerChangeRequest request) {
    TicketPage page = managedPage(concertId, userId);
    if (concertPermissionChecker.participantBandIds(concertId, request.userId()).isEmpty()) {
      throw new BusinessException(TicketErrorCode.NOT_PARTICIPANT_MEMBER);
    }

    // 지금 계좌 주인을 다시 고르면 바꿀 것도, 알릴 것도 없다
    if (!Objects.equals(page.getAccountOwnerUserId(), request.userId())) {
      page.changeAccountOwner(request.userId());
      eventPublisher.publishEvent(
          new AccountOwnerChangedEvent(concertId, request.userId(), userId));
    }

    return accountOwnerReader.summary(concertId, request.userId());
  }

  // 링크에 들어가는 값. 32자 랜덤이라 추측하기 어렵다
  private String newSlug() {
    return UUID.randomUUID().toString().replace("-", "");
  }

  // 판매 관리는 주최 대표자만 (#34). 공연 행 락으로 같은 페이지의 상태 변경을 차례로 처리한다
  public void pause(Long concertId, Long userId) {
    TicketPage page = managedPage(concertId, userId);
    requireStatus(page, TicketPageStatus.SELLING);
    page.pause();
  }

  public void resume(Long concertId, Long userId) {
    TicketPage page = managedPage(concertId, userId);
    requireStatus(page, TicketPageStatus.PAUSED);
    page.resume();
  }

  public void close(Long concertId, Long userId) {
    TicketPage page = managedPage(concertId, userId);
    requireStatus(page, TicketPageStatus.SELLING, TicketPageStatus.PAUSED);
    page.close();
  }

  private TicketPage managedPage(Long concertId, Long userId) {
    Concert concert =
        concertRepository
            .findByIdAndDeletedAtIsNull(concertId)
            .orElseThrow(() -> new BusinessException(ConcertErrorCode.CONCERT_NOT_FOUND));
    concertPermissionChecker.checkLeader(userId, concert.getHostBandId());
    return activePage(concertId);
  }

  private TicketPage activePage(Long concertId) {
    return ticketPageRepository
        .findByConcertIdAndDeactivatedAtIsNull(concertId)
        .orElseThrow(() -> new BusinessException(TicketErrorCode.TICKET_PAGE_NOT_FOUND));
  }

  // 공연 시작이 지나 자동 마감된 페이지도 마감으로 보고 판단한다
  private void requireStatus(TicketPage page, TicketPageStatus... allowed) {
    TicketPageStatus current = currentStatus(page);
    if (!Arrays.asList(allowed).contains(current)) {
      throw new BusinessException(TicketErrorCode.INVALID_STATUS_TRANSITION);
    }
  }

  private TicketPageStatus currentStatus(TicketPage page) {
    LocalDateTime performStartAt =
        concertSnapshotMapper.read(page.getConcertSnapshot()).performStartAt();
    return page.currentStatus(performStartAt, LocalDateTime.now(clock));
  }
}
