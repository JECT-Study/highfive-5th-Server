package com.ject.highfive.band.repository;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.ject.highfive.band.entity.Band;
import com.ject.highfive.band.entity.BandMember;
import com.ject.highfive.band.entity.BandMemberStatus;
import com.ject.highfive.band.entity.BandStatus;
import com.ject.highfive.code.entity.CareerLevel;
import com.ject.highfive.code.entity.RegionCode;
import com.ject.highfive.global.exception.ConstraintViolations;
import com.ject.highfive.support.MySqlRepositoryTest;
import com.ject.highfive.user.entity.User;
import com.ject.highfive.user.repository.UserRepository;
import java.time.LocalDateTime;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;

// V3 마이그레이션의 밴드 테이블 제약을 실제 MySQL에서 확인한다 (utf8mb4_bin, UNIQUE)
@MySqlRepositoryTest
class BandRepositoryTest {

  @Autowired BandRepository bandRepository;
  @Autowired BandMemberRepository bandMemberRepository;
  @Autowired UserRepository userRepository;

  private static Band band(String name, String inviteCode) {
    return Band.builder()
        .name(name)
        .careerLevel(CareerLevel.Y1_TO_3)
        .declaredMemberCount(4)
        .regionCode(RegionCode.SEOUL)
        .inviteCode(inviteCode)
        .createdByUserId(1L)
        .build();
  }

  @Test
  @DisplayName("밴드 이름은 대소문자를 구분한다: Rock과 rock은 둘 다 만들 수 있다")
  void nameIsCaseSensitive() {
    bandRepository.saveAndFlush(band("Rock", "AAAA"));
    bandRepository.saveAndFlush(band("rock", "BBBB"));

    assertThat(bandRepository.existsByActiveName("Rock")).isTrue();
    assertThat(bandRepository.existsByActiveName("ROCK")).isFalse();
  }

  @Test
  @DisplayName("살아 있는 밴드끼리 같은 이름은 active_name UNIQUE로 막히고, 서비스가 이름 충돌로 알아본다")
  void sameActiveNameIsUnique() {
    bandRepository.saveAndFlush(band("새벽세시", "CCCC"));

    assertThatThrownBy(() -> bandRepository.saveAndFlush(band("새벽세시", "DDDD")))
        .isInstanceOf(DataIntegrityViolationException.class)
        .satisfies(
            e ->
                assertThat(
                        ConstraintViolations.isViolationOf(
                            (DataIntegrityViolationException) e,
                            Band.ACTIVE_NAME_UNIQUE_CONSTRAINT))
                    .isTrue());
  }

  @Test
  @DisplayName("방 코드도 대소문자를 구분해 저장하고 겹치면 막는다")
  void inviteCodeIsUnique() {
    bandRepository.saveAndFlush(band("코드밴드", "EEEE"));

    assertThat(bandRepository.existsByInviteCode("EEEE")).isTrue();
    assertThat(bandRepository.existsByInviteCode("eeee")).isFalse();
    assertThatThrownBy(() -> bandRepository.saveAndFlush(band("다른밴드", "EEEE")))
        .isInstanceOf(DataIntegrityViolationException.class)
        // 실제 MySQL 오류에서도 방 코드 충돌을 이름 충돌(BAND_001)로 잘못 보지 않는다
        .satisfies(
            e ->
                assertThat(
                        ConstraintViolations.isViolationOf(
                            (DataIntegrityViolationException) e,
                            Band.ACTIVE_NAME_UNIQUE_CONSTRAINT))
                    .isFalse());
  }

  @Test
  @DisplayName("살아 있는 밴드에 ACTIVE로 속해 있으면 hasActiveBand 조회가 참이다")
  void activeMembershipQuery() {
    User user = userRepository.saveAndFlush(User.signUp());
    Band band = bandRepository.saveAndFlush(band("소속밴드", "FFFF"));
    bandMemberRepository.saveAndFlush(BandMember.leader(band, user, LocalDateTime.now()));

    assertThat(
            bandMemberRepository.existsByUserIdAndStatusAndBandStatus(
                user.getId(), BandMemberStatus.ACTIVE, BandStatus.ACTIVE))
        .isTrue();
    assertThat(
            bandMemberRepository.existsByUserIdAndStatusAndBandStatus(
                user.getId() + 1, BandMemberStatus.ACTIVE, BandStatus.ACTIVE))
        .isFalse();
  }

  @Test
  @DisplayName("방 코드 합류 조회: 대소문자를 구분하고 삭제된 밴드의 코드는 찾지 않는다")
  void findByInviteCodeForJoin() {
    bandRepository.saveAndFlush(band("합류밴드", "GGGG"));
    Band deleted = band("지운밴드", "HHHH");
    org.springframework.test.util.ReflectionTestUtils.setField(
        deleted, "status", BandStatus.DELETED);
    bandRepository.saveAndFlush(deleted);

    assertThat(bandRepository.findByInviteCodeAndStatus("GGGG", BandStatus.ACTIVE)).isPresent();
    assertThat(bandRepository.findByInviteCodeAndStatus("gggg", BandStatus.ACTIVE)).isEmpty();
    assertThat(bandRepository.findByInviteCodeAndStatus("HHHH", BandStatus.ACTIVE)).isEmpty();
  }

  @Test
  @DisplayName("같은 밴드에 같은 회원 행은 하나뿐이고, 서비스가 그 충돌을 이미 합류로 알아본다")
  void bandUserIsUnique() {
    User user = userRepository.saveAndFlush(User.signUp());
    Band band = bandRepository.saveAndFlush(band("중복합류", "JJJJ"));
    bandMemberRepository.saveAndFlush(BandMember.member(band, user, LocalDateTime.now()));

    assertThatThrownBy(
            () ->
                bandMemberRepository.saveAndFlush(
                    BandMember.member(band, user, LocalDateTime.now())))
        .isInstanceOf(DataIntegrityViolationException.class)
        .satisfies(
            e ->
                assertThat(
                        ConstraintViolations.isViolationOf(
                            (DataIntegrityViolationException) e,
                            BandMember.BAND_USER_UNIQUE_CONSTRAINT))
                    .isTrue());
  }
}
