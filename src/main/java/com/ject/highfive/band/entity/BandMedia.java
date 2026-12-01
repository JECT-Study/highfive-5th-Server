package com.ject.highfive.band.entity;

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

// 밴드 프로필의 사진·영상 (종류별 표시 순서). 수정할 때는 밴드의 행을 모두 지우고 다시 저장한다.
// 지울 때는 BandSnsLink와 같이 벌크 DELETE를 쓴다 (UNIQUE(band_id, media_type, sort_order))
@Getter
@Entity
@Table(
    name = "band_media",
    uniqueConstraints =
        @UniqueConstraint(
            name = "uk_band_media_band_type_order",
            columnNames = {"band_id", "media_type", "sort_order"}))
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class BandMedia {

  // BE 임시안: 사진 10장, 영상 링크 5개 (명세에 개수가 없어 결정 로그에서 PM 확인)
  public static final int MAX_PHOTOS = 10;
  public static final int MAX_VIDEOS = 5;

  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;

  @ManyToOne(fetch = FetchType.LAZY, optional = false)
  @JoinColumn(name = "band_id", nullable = false)
  private Band band;

  @Enumerated(EnumType.STRING)
  @Column(name = "media_type", nullable = false, length = 10)
  private BandMediaType mediaType;

  @Column(nullable = false, length = Band.URL_MAX_LENGTH)
  private String url;

  @Column(name = "sort_order", nullable = false)
  private int sortOrder;

  public BandMedia(Band band, BandMediaType mediaType, String url, int sortOrder) {
    this.band = band;
    this.mediaType = mediaType;
    this.url = url;
    this.sortOrder = sortOrder;
  }
}
