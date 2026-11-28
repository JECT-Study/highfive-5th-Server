package com.ject.highfive.band.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.willThrow;
import static org.mockito.Mockito.mock;

import com.ject.highfive.band.dto.BandCreateRequest;
import com.ject.highfive.band.dto.BandCreateResponse;
import com.ject.highfive.band.exception.BandErrorCode;
import com.ject.highfive.band.repository.BandGenreRepository;
import com.ject.highfive.band.repository.BandMemberRepository;
import com.ject.highfive.band.repository.BandPositionRepository;
import com.ject.highfive.band.repository.BandRepository;
import com.ject.highfive.global.exception.BusinessException;
import com.ject.highfive.user.entity.User;
import com.ject.highfive.user.exception.UserErrorCode;
import com.ject.highfive.user.repository.UserRepository;
import java.sql.SQLException;
import java.time.Clock;
import java.util.List;
import java.util.Optional;
import org.hibernate.exception.ConstraintViolationException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;

class BandServiceTest {

  private final BandRepository bandRepository = mock(BandRepository.class);
  private final UserRepository userRepository = mock(UserRepository.class);
  private final InviteCodeGenerator inviteCodeGenerator = mock(InviteCodeGenerator.class);
  private final BandService service =
      new BandService(
          bandRepository,
          mock(BandMemberRepository.class),
          mock(BandGenreRepository.class),
          mock(BandPositionRepository.class),
          userRepository,
          inviteCodeGenerator,
          Clock.systemDefaultZone());

  private static BandCreateRequest request() {
    return new BandCreateRequest(
        "새벽세시", List.of("ROCK"), List.of("VOCAL"), null, null, "Y1_TO_3", 4, "SEOUL", null, null);
  }

  private static DataIntegrityViolationException violation(String constraintName) {
    return new DataIntegrityViolationException(
        "could not execute statement",
        new ConstraintViolationException(
            "constraint violation", new SQLException("duplicate"), constraintName));
  }

  @BeforeEach
  void existingUser() {
    given(userRepository.findById(1L)).willReturn(Optional.of(User.signUp()));
    given(inviteCodeGenerator.generate()).willReturn("AAAA");
  }

  @Test
  @DisplayName("방 코드가 이미 있으면 겹치지 않을 때까지 다시 만든다")
  void retriesInviteCodeUntilUnique() {
    given(inviteCodeGenerator.generate()).willReturn("AAAA", "BBBB");
    given(bandRepository.existsByInviteCode("AAAA")).willReturn(true);

    BandCreateResponse response = service.create(1L, request());

    assertThat(response.inviteCode()).isEqualTo("BBBB");
  }

  @Test
  @DisplayName("방 코드가 계속 겹치면 서버 오류로 드러낸다 (코드가 바닥난 경우)")
  void failsWhenInviteCodesRunOut() {
    given(bandRepository.existsByInviteCode(anyString())).willReturn(true);

    assertThatThrownBy(() -> service.create(1L, request()))
        .isInstanceOf(IllegalStateException.class);
  }

  @Test
  @DisplayName("저장 순간 다른 밴드가 같은 이름을 먼저 쓰면(active_name UNIQUE) BAND_001")
  void nameConflictAtSaveIsBand001() {
    willThrow(violation("uk_bands_active_name")).given(bandRepository).saveAndFlush(any());

    assertThatThrownBy(() -> service.create(1L, request()))
        .isInstanceOf(BusinessException.class)
        .extracting(e -> ((BusinessException) e).getErrorCode())
        .isEqualTo(BandErrorCode.NAME_DUPLICATED);
  }

  @Test
  @DisplayName("이름이 아닌 무결성 오류는 BAND_001로 숨기지 않는다(500)")
  void otherIntegrityErrorIsRethrown() {
    willThrow(violation("uk_bands_invite_code")).given(bandRepository).saveAndFlush(any());

    assertThatThrownBy(() -> service.create(1L, request()))
        .isInstanceOf(DataIntegrityViolationException.class);
  }

  @Test
  @DisplayName("회원이 없으면 USER_005")
  void unknownUserIsNotFound() {
    assertThatThrownBy(() -> service.create(99L, request()))
        .isInstanceOf(BusinessException.class)
        .extracting(e -> ((BusinessException) e).getErrorCode())
        .isEqualTo(UserErrorCode.USER_NOT_FOUND);
  }
}
