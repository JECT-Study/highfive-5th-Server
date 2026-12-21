package com.ject.highfive.user.service;

import com.ject.highfive.auth.repository.RefreshTokenRepository;
import com.ject.highfive.band.entity.Band;
import com.ject.highfive.band.entity.BandMember;
import com.ject.highfive.band.entity.BandMemberStatus;
import com.ject.highfive.band.entity.BandStatus;
import com.ject.highfive.band.repository.BandMemberRepository;
import com.ject.highfive.band.repository.BandRepository;
import com.ject.highfive.band.service.BandLeaderDelegatedEvent;
import com.ject.highfive.booking.entity.BookingCancelState;
import com.ject.highfive.booking.repository.BookingRepository;
import com.ject.highfive.concert.entity.Concert;
import com.ject.highfive.concert.entity.ConcertTeamStatus;
import com.ject.highfive.concert.repository.ConcertRepository;
import com.ject.highfive.concert.repository.ConcertTeamRepository;
import com.ject.highfive.global.exception.BusinessException;
import com.ject.highfive.user.config.WithdrawalProperties;
import com.ject.highfive.user.dto.WithdrawalBlockType;
import com.ject.highfive.user.dto.WithdrawalCheckResponse;
import com.ject.highfive.user.dto.WithdrawalCheckResponse.BandToDelete;
import com.ject.highfive.user.dto.WithdrawalCheckResponse.Blocker;
import com.ject.highfive.user.entity.SocialProvider;
import com.ject.highfive.user.entity.User;
import com.ject.highfive.user.entity.UserSocialAccount;
import com.ject.highfive.user.entity.UserStatus;
import com.ject.highfive.user.exception.UserErrorCode;
import com.ject.highfive.user.repository.UserGenreRepository;
import com.ject.highfive.user.repository.UserPositionRepository;
import com.ject.highfive.user.repository.UserRepository;
import com.ject.highfive.user.repository.UserSocialAccountRepository;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

// 회원 탈퇴와 탈퇴 가능 여부 조회 (계정 설정).
// 막는 조건: 다른 팀원이 있는 밴드의 대표자(먼저 위임), 혼자인 밴드(탈퇴하면 삭제)가 주최·참여 중인
// 끝나지 않은 공연, 혼자인 밴드가 주최한 공연의 취소 처리(환불 필요·입금 확인 필요)가 남은 신청.
// 탈퇴하면 모든 밴드에서 나가고 혼자인 밴드는 삭제한다. 글·댓글·채팅·신청·입장 기록은 남기고
// 계좌 주인은 읽을 때 주최 대표자로 넘어간다(AccountOwnerReader).
// 유저 테스트 기간에는 설정(WithdrawalProperties)으로 막는 조건을 끌 수 있다 (JECT-339)
@Service
@RequiredArgsConstructor
public class UserWithdrawalService {

  // 관객이 취소했지만 계좌 주인이 아직 처리하지 않은 상태. 밴드가 사라지면 처리할 사람이 없다
  private static final List<BookingCancelState> PENDING_CANCEL_STATES =
      List.of(BookingCancelState.REFUND_NEEDED, BookingCancelState.PAYMENT_CHECK_NEEDED);

  private final UserRepository userRepository;
  private final UserGenreRepository userGenreRepository;
  private final UserPositionRepository userPositionRepository;
  private final UserSocialAccountRepository userSocialAccountRepository;
  private final BandMemberRepository bandMemberRepository;
  private final BandRepository bandRepository;
  private final ConcertTeamRepository concertTeamRepository;
  private final ConcertRepository concertRepository;
  private final BookingRepository bookingRepository;
  private final RefreshTokenRepository refreshTokenRepository;
  private final ApplicationEventPublisher eventPublisher;
  private final Clock clock;
  private final WithdrawalProperties withdrawalProperties;

  @Transactional(readOnly = true)
  public WithdrawalCheckResponse check(Long userId) {
    User user =
        userRepository
            .findById(userId)
            .orElseThrow(() -> new BusinessException(UserErrorCode.USER_NOT_FOUND));
    requireNotWithdrawn(user);
    List<BandMember> memberships =
        bandMemberRepository.findMyBands(userId, BandMemberStatus.ACTIVE, BandStatus.ACTIVE);
    Evaluation evaluation = evaluate(memberships);
    return WithdrawalCheckResponse.of(
        evaluation.blockers(),
        evaluation.bandsToDelete().stream()
            .map(band -> new BandToDelete(band.getId(), band.getName()))
            .toList());
  }

  // 조회 이후 상황이 바뀌었을 수 있으므로 같은 조건을 다시 확인하고, 막히면 USER_006.
  // 잠금 순서는 회원 → 밴드(id 순) → 소속. 위임·내보내기·합류도 밴드 행을 먼저 잠그므로 차례로 처리된다.
  // READ COMMITTED: 잠금을 기다리는 동안 먼저 끝난 위임·합류를 뒤의 일반 조회(팀원 수·공연·신청)도 보게 한다.
  // REPEATABLE READ면 첫 일반 조회 때 고정된 스냅샷을 읽어, 방금 합류한 팀원을 못 보고 밴드를 지울 수 있다
  @Transactional(isolation = Isolation.READ_COMMITTED)
  public void withdraw(Long userId) {
    // 회원 행을 먼저 잠가 같은 회원의 탈퇴·프로필 저장이 겹치지 않게 한다
    User user =
        userRepository
            .findByIdForUpdate(userId)
            .orElseThrow(() -> new BusinessException(UserErrorCode.USER_NOT_FOUND));
    requireNotWithdrawn(user);
    bandRepository.findMyBandsForUpdate(userId, BandMemberStatus.ACTIVE, BandStatus.ACTIVE);
    List<BandMember> memberships =
        bandMemberRepository.findMyBandsForUpdate(
            userId, BandMemberStatus.ACTIVE, BandStatus.ACTIVE);
    Evaluation evaluation = evaluate(memberships);
    if (!evaluation.blockers().isEmpty()) {
      throw new BusinessException(UserErrorCode.WITHDRAWAL_BLOCKED);
    }

    LocalDateTime now = LocalDateTime.now(clock);
    evaluation.bandsToHandOver().forEach(member -> handOverToEarliestMember(member, userId, now));
    final List<Long> leftBandIds =
        memberships.stream().map(member -> member.getBand().getId()).toList();
    final List<Long> deletedBandIds = evaluation.bandsToDelete().stream().map(Band::getId).toList();
    evaluation.bandsToDelete().forEach(band -> band.delete(now));
    user.withdraw(now);
    bandMemberRepository.deleteAllByUserId(userId);
    userGenreRepository.deleteAllByUserId(userId);
    userPositionRepository.deleteAllByUserId(userId);
    final Optional<UserSocialAccount> appleAccount =
        userSocialAccountRepository.findByUserIdAndProvider(userId, SocialProvider.APPLE);
    final String encryptedAppleRefreshToken =
        appleAccount.map(UserSocialAccount::getAppleRefreshToken).orElse(null);
    final String appleClientId = appleAccount.map(UserSocialAccount::getAppleClientId).orElse(null);
    userSocialAccountRepository.deleteAllByUserId(userId);

    eventPublisher.publishEvent(
        new UserWithdrawnEvent(
            userId, leftBandIds, deletedBandIds, now, encryptedAppleRefreshToken, appleClientId));
    // Redis는 트랜잭션에 묶이지 않는다. 뒤에서 롤백되어도 다시 로그인하면 되므로 마지막에 지운다
    refreshTokenRepository.deleteByUserId(userId);
  }

  private void requireNotWithdrawn(User user) {
    if (user.getStatus() == UserStatus.WITHDRAWN) {
      throw new BusinessException(UserErrorCode.USER_NOT_FOUND);
    }
  }

  // 탈퇴 제한을 끈 동안(JECT-339) 다른 팀원이 있는 밴드는 가장 먼저 합류한 팀원에게 대표자를 넘긴다.
  // 밴드 행은 withdraw()에서 이미 잠갔으므로 위임·합류·내보내기와 겹치지 않는다.
  // 알림·채팅 안내는 대표자 위임 API와 같은 이벤트로 보낸다
  private void handOverToEarliestMember(BandMember leader, Long userId, LocalDateTime now) {
    Long bandId = leader.getBand().getId();
    BandMember nextLeader =
        bandMemberRepository.findMembersWithUser(bandId, BandMemberStatus.ACTIVE).stream()
            .filter(member -> !member.getUser().getId().equals(userId))
            .findFirst()
            .orElseThrow(() -> new IllegalStateException("위임할 팀원이 없습니다. bandId=" + bandId));
    leader.handOverLeaderTo(nextLeader);
    eventPublisher.publishEvent(
        new BandLeaderDelegatedEvent(bandId, userId, nextLeader.getUser().getId(), now));
  }

  // 대표자인 밴드마다 남은 팀원을 보고, 혼자인 밴드는 공연·취소 처리 대기를 확인한다.
  // 팀원으로 속한 밴드는 나가기만 하므로 막지 않는다.
  // 탈퇴 제한을 끈 동안에는 막는 항목을 만들지 않고, 팀원이 있는 밴드는 위임 대상으로 모은다
  private Evaluation evaluate(List<BandMember> memberships) {
    boolean restrictionDisabled = withdrawalProperties.restrictionDisabled();
    List<Blocker> blockers = new ArrayList<>();
    List<Band> soloBands = new ArrayList<>();
    List<BandMember> bandsToHandOver = new ArrayList<>();
    for (BandMember member : memberships) {
      if (!member.isActiveLeader()) {
        continue;
      }
      Band band = member.getBand();
      int activeMemberCount =
          (int) bandMemberRepository.countByBandIdAndStatus(band.getId(), BandMemberStatus.ACTIVE);
      if (activeMemberCount > 1 && restrictionDisabled) {
        bandsToHandOver.add(member);
      } else if (activeMemberCount > 1) {
        blockers.add(
            new Blocker(
                WithdrawalBlockType.LEADER_HAS_MEMBERS,
                band.getId(),
                band.getName(),
                activeMemberCount,
                null,
                null));
      } else {
        soloBands.add(band);
      }
    }
    if (!soloBands.isEmpty() && !restrictionDisabled) {
      blockers.addAll(soloBandBlockers(soloBands));
    }
    return new Evaluation(blockers, soloBands, bandsToHandOver);
  }

  private List<Blocker> soloBandBlockers(List<Band> soloBands) {
    Map<Long, Band> bandsById =
        soloBands.stream().collect(Collectors.toMap(Band::getId, Function.identity()));
    LocalDate today = LocalDate.now(clock);
    List<Blocker> blockers = new ArrayList<>();

    // 공연이 끝나기 전에 팀이 사라지면 라인업·권한이 깨지므로 끝날 때까지 막는다 (주최 팀도 참여 팀 행이 있다)
    concertTeamRepository
        .findWithConcertByBandIdIn(bandsById.keySet(), ConcertTeamStatus.JOINED)
        .stream()
        .filter(team -> !team.getConcert().hasEnded(today))
        .forEach(
            team ->
                blockers.add(
                    blocker(
                        WithdrawalBlockType.CONCERT_NOT_ENDED,
                        bandsById.get(team.getBandId()),
                        team.getConcert())));

    // 끝난 공연이라도 취소 처리(환불·입금 확인)가 남으면 막는다. 티켓 판매는 공연 시작에 자동 마감되므로 따로 보지 않는다
    List<Concert> hosted =
        concertRepository.findAllByHostBandIdInAndDeletedAtIsNullOrderByIdAsc(bandsById.keySet());
    if (!hosted.isEmpty()) {
      Set<Long> refundPending =
          new HashSet<>(
              bookingRepository.findConcertIdsWithCancelStateIn(
                  hosted.stream().map(Concert::getId).toList(), PENDING_CANCEL_STATES));
      hosted.stream()
          .filter(concert -> refundPending.contains(concert.getId()))
          .forEach(
              concert ->
                  blockers.add(
                      blocker(
                          WithdrawalBlockType.REFUND_PENDING,
                          bandsById.get(concert.getHostBandId()),
                          concert)));
    }
    return blockers;
  }

  private Blocker blocker(WithdrawalBlockType type, Band band, Concert concert) {
    return new Blocker(type, band.getId(), band.getName(), 1, concert.getId(), concert.getTitle());
  }

  private record Evaluation(
      List<Blocker> blockers, List<Band> bandsToDelete, List<BandMember> bandsToHandOver) {}
}
