package com.ject.highfive.band.service;

import com.ject.highfive.band.dto.BandCreateRequest;
import com.ject.highfive.band.dto.BandCreateResponse;
import com.ject.highfive.band.dto.BandNameAvailabilityResponse;
import com.ject.highfive.band.entity.Band;
import com.ject.highfive.band.entity.BandGenre;
import com.ject.highfive.band.entity.BandMember;
import com.ject.highfive.band.entity.BandPosition;
import com.ject.highfive.band.exception.BandErrorCode;
import com.ject.highfive.band.repository.BandGenreRepository;
import com.ject.highfive.band.repository.BandMemberRepository;
import com.ject.highfive.band.repository.BandPositionRepository;
import com.ject.highfive.band.repository.BandRepository;
import com.ject.highfive.global.exception.BusinessException;
import com.ject.highfive.global.exception.ConstraintViolations;
import com.ject.highfive.user.entity.User;
import com.ject.highfive.user.exception.UserErrorCode;
import com.ject.highfive.user.repository.UserRepository;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.regex.Pattern;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

// 밴드 생성·밴드 이름 사용 가능 여부 (#4)
@Service
@RequiredArgsConstructor
public class BandService {

  // 방 코드는 약 100만 가지라 거의 한 번에 정해진다. 계속 겹치면 코드가 바닥난 것이므로 서버 오류로 드러낸다
  private static final int INVITE_CODE_MAX_ATTEMPTS = 10;
  private static final Pattern NAME_PATTERN = Pattern.compile(Band.NAME_REGEX);

  private final BandRepository bandRepository;
  private final BandMemberRepository bandMemberRepository;
  private final BandGenreRepository bandGenreRepository;
  private final BandPositionRepository bandPositionRepository;
  private final UserRepository userRepository;
  private final InviteCodeGenerator inviteCodeGenerator;
  private final Clock clock;

  // 형식·중복 오류도 에러가 아니라 available: false + 사유로 돌려준다
  @Transactional(readOnly = true)
  public BandNameAvailabilityResponse checkNameAvailability(String name) {
    if (name.isBlank() || name.length() > Band.NAME_MAX_LENGTH) {
      return BandNameAvailabilityResponse.unavailable(BandNameAvailabilityResponse.INVALID_LENGTH);
    }
    if (!NAME_PATTERN.matcher(name).matches()) {
      return BandNameAvailabilityResponse.unavailable(
          BandNameAvailabilityResponse.INVALID_CHARACTER);
    }
    if (bandRepository.existsByActiveName(name)) {
      return BandNameAvailabilityResponse.unavailable(BandNameAvailabilityResponse.DUPLICATED);
    }
    return BandNameAvailabilityResponse.usable();
  }

  // 밴드·대표자(만든 회원)·장르·포지션을 한 트랜잭션으로 저장하고 방 코드를 발급한다
  @Transactional
  public BandCreateResponse create(Long userId, BandCreateRequest request) {
    User user =
        userRepository
            .findById(userId)
            .orElseThrow(() -> new BusinessException(UserErrorCode.USER_NOT_FOUND));
    // TODO: 가입 중(PENDING, 약관·프로필 미완료)·탈퇴 회원 차단 (결정 #53 FE 확인 후 공통 가드로 일괄 적용)
    // TODO: profileImageUrl은 이미지 저장소(CloudFront) 주소만 허용한다 (JECT-247 저장소 구성 후)
    if (bandRepository.existsByActiveName(request.name())) {
      throw new BusinessException(BandErrorCode.NAME_DUPLICATED);
    }
    Band band =
        Band.builder()
            .name(request.name())
            .careerLevel(request.career())
            .declaredMemberCount(request.memberCount())
            .regionCode(request.region())
            .introduction(request.introductionOrNull())
            .profileImageUrl(request.profileImageUrlOrNull())
            .inviteCode(newInviteCode())
            .createdByUserId(userId)
            .build();
    try {
      // 위 확인과 저장 사이에 다른 회원이 같은 이름으로 밴드를 만들면 active_name UNIQUE에 걸린다
      bandRepository.saveAndFlush(band);
    } catch (DataIntegrityViolationException e) {
      if (ConstraintViolations.isViolationOf(e, Band.ACTIVE_NAME_UNIQUE_CONSTRAINT)) {
        throw new BusinessException(BandErrorCode.NAME_DUPLICATED);
      }
      throw e;
    }
    bandMemberRepository.save(BandMember.leader(band, user, LocalDateTime.now(clock)));
    String genreCustomName = request.trimmedGenreCustomName();
    String positionCustomName = request.trimmedPositionCustomName();
    bandGenreRepository.saveAll(
        request.genres().stream()
            .map(genre -> new BandGenre(band, genre, genreCustomName))
            .toList());
    bandPositionRepository.saveAll(
        request.positions().stream()
            .map(position -> new BandPosition(band, position, positionCustomName))
            .toList());
    return BandCreateResponse.from(band);
  }

  private String newInviteCode() {
    for (int attempt = 0; attempt < INVITE_CODE_MAX_ATTEMPTS; attempt++) {
      String code = inviteCodeGenerator.generate();
      if (!bandRepository.existsByInviteCode(code)) {
        return code;
      }
    }
    throw new IllegalStateException("겹치지 않는 방 코드를 만들지 못했습니다.");
  }
}
