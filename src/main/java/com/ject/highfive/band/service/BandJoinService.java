package com.ject.highfive.band.service;

import com.ject.highfive.band.dto.BandJoinRequest;
import com.ject.highfive.band.dto.BandJoinResponse;
import com.ject.highfive.band.dto.BandPreviewResponse;
import com.ject.highfive.band.entity.Band;
import com.ject.highfive.band.entity.BandGenre;
import com.ject.highfive.band.entity.BandMember;
import com.ject.highfive.band.entity.BandMemberStatus;
import com.ject.highfive.band.entity.BandRole;
import com.ject.highfive.band.entity.BandStatus;
import com.ject.highfive.band.exception.BandErrorCode;
import com.ject.highfive.band.repository.BandGenreRepository;
import com.ject.highfive.band.repository.BandMemberRepository;
import com.ject.highfive.band.repository.BandRepository;
import com.ject.highfive.global.exception.BusinessException;
import com.ject.highfive.global.exception.ConstraintViolations;
import com.ject.highfive.user.entity.User;
import com.ject.highfive.user.exception.UserErrorCode;
import com.ject.highfive.user.repository.UserRepository;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

// 방 코드로 밴드 합류 (#5): 승인 없이 바로 팀원이 된다
@Service
@RequiredArgsConstructor
public class BandJoinService {

  private final BandRepository bandRepository;
  private final BandMemberRepository bandMemberRepository;
  private final BandGenreRepository bandGenreRepository;
  private final UserRepository userRepository;
  private final Clock clock;

  // 방 코드 합류 전 확인 조회: 합류 전에 "이 밴드가 맞나요?" 바텀시트에 보여 줄 정보만 읽는다
  @Transactional(readOnly = true)
  public BandPreviewResponse preview(Long userId, String inviteCode) {
    // TODO: 방 코드 무차별 대입 방어 (출시 전) — join과 함께 회원별 실패(BAND_002) 횟수를 제한한다
    Band band =
        bandRepository
            .findByInviteCodeAndStatus(Band.normalizeInviteCode(inviteCode), BandStatus.ACTIVE)
            .orElseThrow(() -> new BusinessException(BandErrorCode.INVITE_CODE_NOT_FOUND));
    if (bandMemberRepository.existsByBandIdAndUserIdAndStatus(
        band.getId(), userId, BandMemberStatus.ACTIVE)) {
      throw new BusinessException(BandErrorCode.ALREADY_JOINED);
    }
    String leaderNickname =
        bandMemberRepository
            .findByBandIdAndRoleAndStatusWithUser(
                band.getId(), BandRole.LEADER, BandMemberStatus.ACTIVE)
            .map(member -> member.getUser().getNickname())
            .orElse(null);
    List<BandGenre> genres = bandGenreRepository.findAllByBandIdOrderByIdAsc(band.getId());
    return BandPreviewResponse.of(band, leaderNickname, genres);
  }

  @Transactional
  public BandJoinResponse join(Long userId, BandJoinRequest request) {
    // TODO: 방 코드 무차별 대입 방어 (출시 전). 코드가 약 100만 가지이고 승인 없이 합류하므로,
    //  회원별로 짧은 시간 안의 실패(BAND_002) 횟수를 Redis로 세어 넘으면 429로 막는다. 기준은 팀과 정한다
    // 밴드 행을 잠가 혼자인 대표자의 탈퇴(밴드 삭제)·위임과 차례로 처리한다. 삭제된 밴드에 팀원이 생기지 않게.
    // 락은 트랜잭션의 첫 SQL이어야 뒤의 일반 조회가 락 이후의 값을 본다 (MySQL REPEATABLE READ 스냅샷)
    Band band =
        bandRepository
            .findForUpdateByInviteCode(request.normalizedInviteCode(), BandStatus.ACTIVE)
            .orElseThrow(() -> new BusinessException(BandErrorCode.INVITE_CODE_NOT_FOUND));
    User user =
        userRepository
            .findById(userId)
            .orElseThrow(() -> new BusinessException(UserErrorCode.USER_NOT_FOUND));
    // TODO: 가입 중(PENDING, 약관·프로필 미완료)·탈퇴 회원 차단 (FE와 정책 확인 후 공통 가드로 일괄 적용)
    LocalDateTime now = LocalDateTime.now(clock);
    Optional<BandMember> existing =
        bandMemberRepository.findByBandIdAndUserId(band.getId(), userId);
    if (existing.isPresent()) {
      BandMember member = existing.get();
      if (member.isActive()) {
        throw new BusinessException(BandErrorCode.ALREADY_JOINED);
      }
      // 나갔던 밴드에 다시 합류하면 같은 행을 되돌린다 (UNIQUE(band_id, user_id))
      member.rejoin(now);
      return BandJoinResponse.from(band);
    }
    try {
      // 합류 버튼을 동시에 두 번 누르면 두 요청 모두 위 조회를 통과해 둘째가 UNIQUE에 걸린다
      bandMemberRepository.saveAndFlush(BandMember.member(band, user, now));
    } catch (DataIntegrityViolationException e) {
      if (ConstraintViolations.isViolationOf(e, BandMember.BAND_USER_UNIQUE_CONSTRAINT)) {
        throw new BusinessException(BandErrorCode.ALREADY_JOINED);
      }
      throw e;
    }
    return BandJoinResponse.from(band);
  }
}
