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

// 밴드 SNS 링크 (밴드당 최대 5개, 표시 순서대로). 수정할 때는 밴드의 행을 모두 지우고 다시 저장한다.
// 지울 때는 deleteAll이 아니라 @Modifying(flushAutomatically = true) 벌크 DELETE를 쓴다: Hibernate는
// INSERT를 DELETE보다 먼저 내보내서 같은 sort_order를 다시 쓰면 UNIQUE(band_id, sort_order)에 걸린다
@Getter
@Entity
@Table(
    name = "band_sns_links",
    uniqueConstraints =
        @UniqueConstraint(
            name = "uk_band_sns_links_band_order",
            columnNames = {"band_id", "sort_order"}))
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class BandSnsLink {

  public static final int MAX_COUNT = 5;

  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;

  @ManyToOne(fetch = FetchType.LAZY, optional = false)
  @JoinColumn(name = "band_id", nullable = false)
  private Band band;

  @Column(nullable = false, length = Band.URL_MAX_LENGTH)
  private String url;

  @Column(name = "sort_order", nullable = false)
  private int sortOrder;

  public BandSnsLink(Band band, String url, int sortOrder) {
    this.band = band;
    this.url = url;
    this.sortOrder = sortOrder;
  }
}
