package com.ject.highfive.concert.entity;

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
import java.util.Objects;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

// 공연의 연주 장르 (여러 개). 밴드(BandGenre)와 같게 장르 기타(ETC) 행에만 custom_name이 있다
@Getter
@Entity
@Table(
    name = "concert_genres",
    uniqueConstraints =
        @UniqueConstraint(
            name = "uk_concert_genres_concert_genre",
            columnNames = {"concert_id", "genre_code"}))
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class ConcertGenre {

  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;

  @ManyToOne(fetch = FetchType.LAZY, optional = false)
  @JoinColumn(name = "concert_id", nullable = false)
  private Concert concert;

  @Enumerated(EnumType.STRING)
  @Column(name = "genre_code", nullable = false, length = 30)
  private Genre genreCode;

  @Column(name = "custom_name", length = 10)
  private String customName;

  // 장르 행은 Concert를 통해서만 만든다
  ConcertGenre(Concert concert, Genre genreCode, String customName) {
    this.concert = concert;
    this.genreCode = genreCode;
    changeCustomName(customName);
  }

  // 값이 실제로 바뀌었으면 true
  boolean changeCustomName(String customName) {
    String next = genreCode == Genre.ETC ? customName : null;
    boolean changed = !Objects.equals(this.customName, next);
    this.customName = next;
    return changed;
  }
}
