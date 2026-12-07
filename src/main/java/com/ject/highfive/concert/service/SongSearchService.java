package com.ject.highfive.concert.service;

import com.ject.highfive.concert.dto.SongSearchResponse;
import com.ject.highfive.concert.music.SpotifyClient;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

// 외부 호출에 트랜잭션을 물지 않으려고 @Transactional을 붙이지 않는다
@Service
@RequiredArgsConstructor
public class SongSearchService {

  private final SpotifyClient spotifyClient;

  public SongSearchResponse search(String keyword) {
    return SongSearchResponse.from(spotifyClient.searchTracks(keyword.strip()));
  }
}
