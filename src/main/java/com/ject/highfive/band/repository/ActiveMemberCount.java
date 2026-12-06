package com.ject.highfive.band.repository;

// 밴드별 현재 팀원(ACTIVE) 수 조회 결과
public interface ActiveMemberCount {

  Long getBandId();

  Long getMemberCount();
}
