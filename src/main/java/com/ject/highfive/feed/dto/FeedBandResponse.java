package com.ject.highfive.feed.dto;

import com.ject.highfive.band.entity.Band;

public record FeedBandResponse(Long bandId, String bandName) {

  public static FeedBandResponse from(Band band) {
    return new FeedBandResponse(band.getId(), band.getName());
  }
}
