package com.ject.highfive.band.dto;

import com.ject.highfive.band.entity.Band;

public record BandJoinResponse(Long bandId, String name) {

  public static BandJoinResponse from(Band band) {
    return new BandJoinResponse(band.getId(), band.getName());
  }
}
