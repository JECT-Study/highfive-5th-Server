package com.ject.highfive.band.entity;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.ject.highfive.code.entity.CareerLevel;
import com.ject.highfive.code.entity.RegionCode;
import com.ject.highfive.user.entity.User;
import java.time.LocalDateTime;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

// 위임·내보내기는 서비스가 먼저 거르지만, 잘못 불러도 대표자가 둘이 되거나 대표자가 빠지지 않게 엔티티에서도 막는다
class BandMemberTest {

  private static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 1, 9, 0);

  private Band band;
  private BandMember leader;
  private BandMember member;

  private static Band band(long id) {
    Band band =
        Band.builder()
            .name("밴드" + id)
            .careerLevel(CareerLevel.Y1_TO_3)
            .declaredMemberCount(4)
            .regionCode(RegionCode.SEOUL)
            .introduction("소개")
            .inviteCode("AB" + id)
            .createdByUserId(1L)
            .build();
    ReflectionTestUtils.setField(band, "id", id);
    return band;
  }

  @BeforeEach
  void setUp() {
    band = band(1L);
    leader = BandMember.leader(band, User.signUp(), NOW);
    member = BandMember.member(band, User.signUp(), NOW);
  }

  @Test
  @DisplayName("위임하면 대표자는 팀원, 팀원은 대표자가 된다")
  void handOverLeader() {
    leader.handOverLeaderTo(member);

    assertThat(leader.getRole()).isEqualTo(BandRole.MEMBER);
    assertThat(member.getRole()).isEqualTo(BandRole.LEADER);
    assertThat(member.isActiveLeader()).isTrue();
  }

  @Test
  @DisplayName("대표자가 아니거나, 나간 팀원·다른 밴드 팀원에게는 위임할 수 없고 역할도 바뀌지 않는다")
  void handOverLeaderGuards() {
    BandMember other = BandMember.member(band, User.signUp(), NOW);
    assertThatThrownBy(() -> member.handOverLeaderTo(other))
        .isInstanceOf(IllegalStateException.class);

    member.removeFromBand(NOW);
    assertThatThrownBy(() -> leader.handOverLeaderTo(member))
        .isInstanceOf(IllegalStateException.class);

    BandMember otherBandMember = BandMember.member(band(2L), User.signUp(), NOW);
    assertThatThrownBy(() -> leader.handOverLeaderTo(otherBandMember))
        .isInstanceOf(IllegalStateException.class);
    assertThat(leader.getRole()).isEqualTo(BandRole.LEADER);
    assertThat(otherBandMember.getRole()).isEqualTo(BandRole.MEMBER);

    // 저장 전(id 없음) 밴드도 NPE가 아니라 같은 예외로 막는다
    Band unsaved = band(3L);
    ReflectionTestUtils.setField(unsaved, "id", null);
    BandMember unsavedLeader = BandMember.leader(unsaved, User.signUp(), NOW);
    BandMember unsavedMember = BandMember.member(unsaved, User.signUp(), NOW);
    assertThatThrownBy(() -> unsavedLeader.handOverLeaderTo(unsavedMember))
        .isInstanceOf(IllegalStateException.class);
  }

  @Test
  @DisplayName("팀원을 내보내면 LEFT와 나간 시각이 남고, 대표자·이미 나간 팀원은 내보낼 수 없다")
  void removeFromBand() {
    member.removeFromBand(NOW);

    assertThat(member.getStatus()).isEqualTo(BandMemberStatus.LEFT);
    assertThat(member.getLeftAt()).isEqualTo(NOW);
    assertThatThrownBy(() -> member.removeFromBand(NOW)).isInstanceOf(IllegalStateException.class);
    assertThatThrownBy(() -> leader.removeFromBand(NOW)).isInstanceOf(IllegalStateException.class);
    assertThat(leader.isActiveLeader()).isTrue();
  }

  @Test
  @DisplayName("탈퇴로 나가면 역할과 상관없이 LEFT와 나간 시각이 남고, 이미 나간 행에는 부를 수 없다")
  void leaveOnWithdrawal() {
    leader.leaveOnWithdrawal(NOW);
    member.leaveOnWithdrawal(NOW);

    assertThat(leader.getStatus()).isEqualTo(BandMemberStatus.LEFT);
    assertThat(leader.getLeftAt()).isEqualTo(NOW);
    assertThat(member.getStatus()).isEqualTo(BandMemberStatus.LEFT);
    assertThatThrownBy(() -> member.leaveOnWithdrawal(NOW))
        .isInstanceOf(IllegalStateException.class);
  }
}
