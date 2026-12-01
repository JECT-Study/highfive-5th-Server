package com.ject.highfive.concert.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

// 팀별 셋리스트 곡. 변경 메서드와 곡을 넣는 API는 JECT-234가 만든다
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

  @Builder
  private SetlistItem(Long concertTeamId, String songTitle, String artist, int playOrder) {
    this.concertTeamId = concertTeamId;
    this.songTitle = songTitle;
    this.artist = artist;
    this.playOrder = playOrder;
  }
}
