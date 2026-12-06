package com.ject.highfive.band.entity;

import com.ject.highfive.global.common.entity.BaseTimeEntity;
import com.ject.highfive.user.entity.User;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import java.time.LocalDateTime;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

// 회원과 밴드를 잇는 소속 + 역할(대표자/팀원). 합동공연·티켓·채팅 권한 판단의 시작점
// 팀원 파트는 따로 두지 않고 개인 프로필 포지션을 보여 준다
@Getter
@Entity
@Table(
    name = "band_members",
    uniqueConstraints =
        @UniqueConstraint(
            name = BandMember.BAND_USER_UNIQUE_CONSTRAINT,
            columnNames = {"band_id", "user_id"}))
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class BandMember extends BaseTimeEntity {

  public static final String BAND_USER_UNIQUE_CONSTRAINT = "uk_band_members_band_user";

  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;

  @ManyToOne(fetch = FetchType.LAZY, optional = false)
  @JoinColumn(name = "band_id", nullable = false)
  private Band band;

  @ManyToOne(fetch = FetchType.LAZY, optional = false)
  @JoinColumn(name = "user_id", nullable = false)
  private User user;

  @Enumerated(EnumType.STRING)
  @Column(nullable = false, length = 10)
  private BandRole role;

  @Enumerated(EnumType.STRING)
  @Column(nullable = false, length = 10)
  private BandMemberStatus status;

  @Column(name = "joined_at", nullable = false)
  private LocalDateTime joinedAt;

  @Column(name = "left_at")
  private LocalDateTime leftAt;

  private BandMember(Band band, User user, BandRole role, LocalDateTime joinedAt) {
    this.band = band;
    this.user = user;
    this.role = role;
    this.status = BandMemberStatus.ACTIVE;
    this.joinedAt = joinedAt;
  }

  // 밴드를 만든 회원은 대표자가 된다
  public static BandMember leader(Band band, User user, LocalDateTime joinedAt) {
    return new BandMember(band, user, BandRole.LEADER, joinedAt);
  }

  // 방 코드로 합류한 회원은 팀원이 된다 (승인 없음)
  public static BandMember member(Band band, User user, LocalDateTime joinedAt) {
    return new BandMember(band, user, BandRole.MEMBER, joinedAt);
  }

  public boolean isActive() {
    return status == BandMemberStatus.ACTIVE;
  }

  // 나갔던 밴드에 방 코드로 다시 합류하면 새 행 대신 이 행을 팀원으로 되돌린다.
  // 예전 역할은 이어지지 않는다 (대표자였어도 위임 후 나갔으므로 팀원으로 돌아온다)
  public void rejoin(LocalDateTime joinedAt) {
    // 소속 중인 행에 부르면 대표자가 조용히 팀원으로 바뀌므로 막는다 (합류 서비스는 먼저 BAND_003으로 거른다)
    if (isActive()) {
      throw new IllegalStateException("이미 소속 중인 회원은 다시 합류할 수 없습니다.");
    }
    this.role = BandRole.MEMBER;
    this.status = BandMemberStatus.ACTIVE;
    this.joinedAt = joinedAt;
    this.leftAt = null;
  }

  public boolean isActiveLeader() {
    return isActive() && role == BandRole.LEADER;
  }

  // 대표자 위임 (#51): 지금 대표자는 팀원이 되고, 고른 팀원이 대표자가 된다. 되돌리는 기능은 없다.
  // 주최 대표자·채팅 입력 권한은 "밴드의 현재 LEADER"로 판단하므로 역할만 바꾸면 함께 넘어간다
  public void handOverLeaderTo(BandMember nextLeader) {
    if (!isActiveLeader()) {
      throw new IllegalStateException("지금 대표자만 위임할 수 있습니다.");
    }
    if (!nextLeader.isActive() || nextLeader.role != BandRole.MEMBER) {
      throw new IllegalStateException("지금 소속된 팀원에게만 위임할 수 있습니다.");
    }
    if (band.getId() == null || !band.getId().equals(nextLeader.band.getId())) {
      throw new IllegalStateException("같은 밴드 팀원에게만 위임할 수 있습니다.");
    }
    this.role = BandRole.MEMBER;
    nextLeader.role = BandRole.LEADER;
  }

  // 팀원 내보내기 (#50·#51): 대표자는 내보낼 수 없다(먼저 위임). 다시 들어오려면 방 코드로 합류한다
  public void removeFromBand(LocalDateTime leftAt) {
    if (!isActive() || role != BandRole.MEMBER) {
      throw new IllegalStateException("지금 소속된 팀원만 내보낼 수 있습니다.");
    }
    this.status = BandMemberStatus.LEFT;
    this.leftAt = leftAt;
  }

  // 회원 탈퇴로 소속을 끝낸다. 다른 팀원이 있는 대표자는 탈퇴 서비스가 먼저 막고(위임 필요),
  // 혼자 남은 대표자는 밴드와 함께 정리되므로 역할은 그대로 둔다
  public void leaveOnWithdrawal(LocalDateTime leftAt) {
    if (!isActive()) {
      throw new IllegalStateException("지금 소속된 회원만 탈퇴로 나갈 수 있습니다.");
    }
    this.status = BandMemberStatus.LEFT;
    this.leftAt = leftAt;
  }
}
