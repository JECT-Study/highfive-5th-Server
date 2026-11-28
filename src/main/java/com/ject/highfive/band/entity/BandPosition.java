package com.ject.highfive.band.entity;

import com.ject.highfive.code.entity.PositionCode;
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
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

// 밴드 전체 편성 (여러 개, 예: 보컬·기타·드럼). 팀원 개인이 맡은 파트는 BandMember.positionCode.
// 포지션 직접입력(CUSTOM) 행에만 custom_name이 있다
@Getter
@Entity
@Table(
    name = "band_positions",
    uniqueConstraints =
        @UniqueConstraint(
            name = "uk_band_positions_band_position",
            columnNames = {"band_id", "position_code"}))
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class BandPosition {

  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;

  @ManyToOne(fetch = FetchType.LAZY, optional = false)
  @JoinColumn(name = "band_id", nullable = false)
  private Band band;

  @Enumerated(EnumType.STRING)
  @Column(name = "position_code", nullable = false, length = 20)
  private PositionCode positionCode;

  @Column(name = "custom_name", length = 10)
  private String customName;

  public BandPosition(Band band, PositionCode positionCode, String customName) {
    this.band = band;
    this.positionCode = positionCode;
    this.customName = positionCode.requiresCustomName() ? customName : null;
  }
}
