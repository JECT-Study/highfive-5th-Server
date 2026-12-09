package com.ject.highfive.concert.service;

// 공연 수정으로 날짜·시간·장소 또는 대관비가 바뀌었을 때 (#11, #24, #57).
// scheduleOrPlaceChanged는 신청자에게 다시 알려야 하는 날짜·시간·장소가 바뀌었는지다
public record ConcertInfoUpdatedEvent(
    Long concertId, Long updatedByUserId, boolean scheduleOrPlaceChanged) {}
