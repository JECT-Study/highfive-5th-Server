package com.ject.highfive.concert.music;

// Spotify 검색 결과 한 곡. API 명세 1.9의 songs 항목과 같은 값
public record SpotifyTrack(
    String trackId, String songTitle, String artist, int durationSeconds, String albumImageUrl) {}
