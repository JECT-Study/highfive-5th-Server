package com.ject.highfive.band.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.willThrow;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import com.ject.highfive.band.dto.BandJoinRequest;
import com.ject.highfive.band.entity.Band;
import com.ject.highfive.band.entity.BandMember;
import com.ject.highfive.band.entity.BandMemberStatus;
import com.ject.highfive.band.entity.BandRole;
import com.ject.highfive.band.entity.BandStatus;
import com.ject.highfive.band.exception.BandErrorCode;
import com.ject.highfive.band.repository.BandGenreRepository;
import com.ject.highfive.band.repository.BandMemberRepository;
import com.ject.highfive.band.repository.BandRepository;
import com.ject.highfive.code.entity.CareerLevel;
import com.ject.highfive.code.entity.RegionCode;
import com.ject.highfive.global.config.ClockConfig;
import com.ject.highfive.global.exception.BusinessException;
import com.ject.highfive.user.entity.User;
import com.ject.highfive.user.repository.UserRepository;
import java.sql.SQLException;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.Optional;
import org.hibernate.exception.ConstraintViolationException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.test.util.ReflectionTestUtils;

class BandJoinServiceTest {

  private static final long BAND_ID = 7L;
  private static final long USER_ID = 1L;
  private static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 1, 9, 0);

  private final BandRepository bandRepository = mock(BandRepository.class);
  private final BandMemberRepository bandMemberRepository = mock(BandMemberRepository.class);
  private final BandGenreRepository bandGenreRepository = mock(BandGenreRepository.class);
  private final UserRepository userRepository = mock(UserRepository.class);
  private final BandJoinService service =
      new BandJoinService(
          bandRepository,
          bandMemberRepository,
          bandGenreRepository,
          userRepository,
          Clock.fixed(NOW.atZone(ClockConfig.SERVER_ZONE).toInstant(), ClockConfig.SERVER_ZONE));

  private Band band;

  private static DataIntegrityViolationException violation(String constraintName) {
    return new DataIntegrityViolationException(
        "could not execute statement",
        new ConstraintViolationException(
            "constraint violation", new SQLException("duplicate"), constraintName));
  }

  @BeforeEach
  void setUp() {
    band =
        Band.builder()
            .name("새벽세시")
            .careerLevel(CareerLevel.Y1_TO_3)
            .regionCode(RegionCode.SEOUL)
            .inviteCode("K7QX")
            .createdByUserId(2L)
            .build();
    ReflectionTestUtils.setField(band, "id", BAND_ID);
    // 없는 방 코드면 회원을 읽기 전에 끝나므로 쓰지 않는 테스트도 있다
    lenient().when(userRepository.findById(USER_ID)).thenReturn(Optional.of(User.signUp()));
    given(bandRepository.findForUpdateByInviteCode("K7QX", BandStatus.ACTIVE))
        .willReturn(Optional.of(band));
  }

  @Test
  @DisplayName("나갔던 밴드에 다시 합류하면 새 행 없이 같은 행을 팀원(ACTIVE)으로 되돌리고 예전 역할은 이어지지 않는다")
  void rejoinRestoresSameRowAsMember() {
    BandMember left = BandMember.leader(band, User.signUp(), LocalDateTime.now().minusDays(30));
    ReflectionTestUtils.setField(left, "status", BandMemberStatus.LEFT);
    ReflectionTestUtils.setField(left, "leftAt", LocalDateTime.now().minusDays(1));
    given(bandMemberRepository.findByBandIdAndUserId(BAND_ID, USER_ID))
        .willReturn(Optional.of(left));

    service.join(USER_ID, new BandJoinRequest("k7qx"));

    assertThat(left.getStatus()).isEqualTo(BandMemberStatus.ACTIVE);
    assertThat(left.getJoinedAt()).isEqualTo(NOW);
    assertThat(left.getRole()).isEqualTo(BandRole.MEMBER);
    assertThat(left.getLeftAt()).isNull();
    verify(bandMemberRepository, never()).saveAndFlush(any());
  }

  @Test
  @DisplayName("소속 중(ACTIVE)인 행에 rejoin을 부르면 대표자를 조용히 강등하지 않고 막는다")
  void rejoinOnActiveMemberIsRejected() {
    BandMember leader = BandMember.leader(band, User.signUp(), NOW.minusDays(1));

    assertThatThrownBy(() -> leader.rejoin(NOW)).isInstanceOf(IllegalStateException.class);
    assertThat(leader.getRole()).isEqualTo(BandRole.LEADER);
  }

  @Test
  @DisplayName("새로 합류하면 주입한 Clock 시각으로 팀원 행을 저장한다")
  void newJoinSavesMemberWithClockTime() {
    given(bandMemberRepository.findByBandIdAndUserId(BAND_ID, USER_ID))
        .willReturn(Optional.empty());

    service.join(USER_ID, new BandJoinRequest("K7QX"));

    verify(bandMemberRepository)
        .saveAndFlush(
            org.mockito.ArgumentMatchers.argThat(
                member ->
                    member.getRole() == BandRole.MEMBER
                        && member.getJoinedAt().equals(NOW)
                        && member.isActive()));
  }

  @Test
  @DisplayName("동시에 두 번 눌러 band_members UNIQUE에 걸리면 BAND_003")
  void concurrentJoinIsAlreadyJoined() {
    given(bandMemberRepository.findByBandIdAndUserId(BAND_ID, USER_ID))
        .willReturn(Optional.empty());
    willThrow(violation("uk_band_members_band_user"))
        .given(bandMemberRepository)
        .saveAndFlush(any());

    assertThatThrownBy(() -> service.join(USER_ID, new BandJoinRequest("K7QX")))
        .isInstanceOf(BusinessException.class)
        .extracting(e -> ((BusinessException) e).getErrorCode())
        .isEqualTo(BandErrorCode.ALREADY_JOINED);
  }

  @Test
  @DisplayName("다른 무결성 오류는 BAND_003으로 숨기지 않는다(500)")
  void otherIntegrityErrorIsRethrown() {
    given(bandMemberRepository.findByBandIdAndUserId(BAND_ID, USER_ID))
        .willReturn(Optional.empty());
    willThrow(violation("fk_band_members_user")).given(bandMemberRepository).saveAndFlush(any());

    assertThatThrownBy(() -> service.join(USER_ID, new BandJoinRequest("K7QX")))
        .isInstanceOf(DataIntegrityViolationException.class);
  }

  @Test
  @DisplayName("삭제된 밴드의 방 코드는 찾지 않아 BAND_002")
  void deletedBandCodeIsNotFound() {
    given(bandRepository.findForUpdateByInviteCode("ZZZZ", BandStatus.ACTIVE))
        .willReturn(Optional.empty());

    assertThatThrownBy(() -> service.join(USER_ID, new BandJoinRequest("zzzz")))
        .isInstanceOf(BusinessException.class)
        .extracting(e -> ((BusinessException) e).getErrorCode())
        .isEqualTo(BandErrorCode.INVITE_CODE_NOT_FOUND);
  }

  @Test
  @DisplayName("합류 전 확인 조회는 락이나 저장 없이 밴드 정보만 읽는다")
  void previewReadsWithoutLockOrWrite() {
    User leader = User.signUp();
    leader.updateProfile("리더", null);
    given(bandRepository.findByInviteCodeAndStatus("K7QX", BandStatus.ACTIVE))
        .willReturn(Optional.of(band));
    given(
            bandMemberRepository.existsByBandIdAndUserIdAndStatus(
                BAND_ID, USER_ID, BandMemberStatus.ACTIVE))
        .willReturn(false);
    given(
            bandMemberRepository.findByBandIdAndRoleAndStatusWithUser(
                BAND_ID, BandRole.LEADER, BandMemberStatus.ACTIVE))
        .willReturn(Optional.of(BandMember.leader(band, leader, NOW)));
    given(bandGenreRepository.findAllByBandIdOrderByIdAsc(BAND_ID)).willReturn(java.util.List.of());

    var response = service.preview(USER_ID, " k7qx ");

    assertThat(response.bandId()).isEqualTo(BAND_ID);
    assertThat(response.leaderNickname()).isEqualTo("리더");
    verify(bandRepository, never()).findForUpdateByInviteCode(any(), any());
    verify(bandMemberRepository, never()).saveAndFlush(any());
  }
}
