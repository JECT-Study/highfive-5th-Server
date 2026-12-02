package com.ject.highfive.band.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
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

// 밴드 활동 지역의 시·군·구 (여러 개, 결정 BE-DEC-94). 시·도는 bands.region_code이고,
// district_code는 행정표준 시·군·구 5자리 또는 "그 시·도 전체"를 뜻하는 ALL(단독)
@Getter
@Entity
@Table(
    name = "band_region_districts",
    uniqueConstraints =
        @UniqueConstraint(
            name = "uk_band_region_districts_band_district",
            columnNames = {"band_id", "district_code"}))
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class BandRegionDistrict {

  public static final int CODE_MAX_LENGTH = 20;

  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;

  @ManyToOne(fetch = FetchType.LAZY, optional = false)
  @JoinColumn(name = "band_id", nullable = false)
  private Band band;

  @Column(name = "district_code", nullable = false, length = CODE_MAX_LENGTH)
  private String districtCode;

  public BandRegionDistrict(Band band, String districtCode) {
    this.band = band;
    this.districtCode = districtCode;
  }
}
