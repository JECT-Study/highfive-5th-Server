package com.ject.highfive.concert.service;

// 주최 대표자가 참여 팀을 공연에서 뺐을 때 (#24)
public record ConcertTeamRemovedEvent(Long concertId, Long bandId, Long removedByUserId) {}
