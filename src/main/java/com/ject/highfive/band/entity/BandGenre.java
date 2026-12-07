package com.ject.highfive.band.entity;

import com.ject.highfive.code.entity.CustomNames;
import com.ject.highfive.code.entity.GenreCode;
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
import java.util.List;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

// 밴드의 연주 장르 (여러 개). 개인 프로필과 같은 코드이고, 장르 기타(ETC) 행에만 custom_name이 있다
@Getter
@Entity
@Table(
    name = "band_genres",
    uniqueConstraints =
        @UniqueConstraint(
            name = "uk_band_genres_band_genre",
            columnNames = {"band_id", "genre_code"}))
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class BandGenre {

  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;

  @ManyToOne(fetch = FetchType.LAZY, optional = false)
  @JoinColumn(name = "band_id", nullable = false)
  private Band band;

  @Enumerated(EnumType.STRING)
  @Column(name = "genre_code", nullable = false, length = 20)
  private GenreCode genreCode;

  @Column(name = "custom_name", length = 10)
  private String customName;

  public BandGenre(Band band, GenreCode genreCode, String customName) {
    this.band = band;
    this.genreCode = genreCode;
    this.customName = genreCode.requiresCustomName() ? customName : null;
  }

  public static List<GenreCode> codesOf(List<BandGenre> rows) {
    return rows.stream().map(BandGenre::getGenreCode).toList();
  }

  // ETC 행에만 값이 있어 값이 있는 첫 행의 것을 돌려준다
  public static String customNameOf(List<BandGenre> rows) {
    return CustomNames.firstOf(rows.stream().map(BandGenre::getCustomName).toList());
  }
}
