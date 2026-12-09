package com.ject.highfive.chat.service;

// 공고 문의를 수락해 문의한 밴드가 공연의 참여 팀이 됐을 때 (#21, #57)
public record ConcertTeamJoinedEvent(Long concertId, Long bandId, Long acceptedByUserId) {}
