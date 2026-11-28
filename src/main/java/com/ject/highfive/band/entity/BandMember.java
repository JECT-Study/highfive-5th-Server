package com.ject.highfive.band.entity;

import com.ject.highfive.code.entity.PositionCode;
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

// 회원과 밴드를 잇는 소속 + 역할(대표자/팀원) + 밴드 안 파트. 합동공연·티켓·채팅 권한 판단의 시작점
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

  // 이 밴드에서 맡은 파트. 대표자가 지정하고 지정 전에는 null (개인 프로필 포지션과 별개)
  @Enumerated(EnumType.STRING)
  @Column(name = "position_code", length = 20)
  private PositionCode positionCode;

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

  // 방 코드로 합류한 회원은 팀원이 된다 (결정 #23, 승인 없음)
  public static BandMember member(Band band, User user, LocalDateTime joinedAt) {
    return new BandMember(band, user, BandRole.MEMBER, joinedAt);
  }

  public boolean isActive() {
    return status == BandMemberStatus.ACTIVE;
  }

  // 나갔던 밴드에 방 코드로 다시 합류하면 새 행 대신 이 행을 팀원으로 되돌린다.
  // 예전 역할·파트는 이어지지 않는다 (대표자였어도 위임 후 나갔으므로 팀원으로 돌아온다)
  public void rejoin(LocalDateTime joinedAt) {
    // 소속 중인 행에 부르면 대표자가 조용히 팀원으로 바뀌므로 막는다 (합류 서비스는 먼저 BAND_003으로 거른다)
    if (isActive()) {
      throw new IllegalStateException("이미 소속 중인 회원은 다시 합류할 수 없습니다.");
    }
    this.role = BandRole.MEMBER;
    this.positionCode = null;
    this.status = BandMemberStatus.ACTIVE;
    this.joinedAt = joinedAt;
    this.leftAt = null;
  }
}
