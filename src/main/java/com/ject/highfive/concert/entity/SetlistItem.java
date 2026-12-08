package com.ject.highfive.concert.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

// 팀별 셋리스트 곡. 저장은 팀 곡 전체를 지우고 다시 넣는 방식이라 변경 메서드는 없다
@Getter
@Entity
@Table(name = "setlist_items")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class SetlistItem {

  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;

  @Column(name = "concert_team_id", nullable = false)
  private Long concertTeamId;

  @Column(name = "song_title", nullable = false, length = 100)
  private String songTitle;

  @Column(name = "artist", length = 100)
  private String artist;

  @Column(name = "play_order", nullable = false)
  private int playOrder;

  @Enumerated(EnumType.STRING)
  @Column(name = "song_type", nullable = false, length = 10)
  private SetlistSongType songType;

  @Column(name = "track_id", length = 50)
  private String trackId;

  @Column(name = "duration_seconds")
  private Integer durationSeconds;

  @Column(name = "album_image_url", length = 500)
  private String albumImageUrl;

  @Builder
  private SetlistItem(
      Long concertTeamId,
      String songTitle,
      String artist,
      int playOrder,
      SetlistSongType songType,
      String trackId,
      Integer durationSeconds,
      String albumImageUrl) {
    this.concertTeamId = concertTeamId;
    this.songTitle = songTitle;
    this.artist = artist;
    this.playOrder = playOrder;
    this.songType = songType;
    this.trackId = trackId;
    this.durationSeconds = durationSeconds;
    this.albumImageUrl = albumImageUrl;
  }
}
