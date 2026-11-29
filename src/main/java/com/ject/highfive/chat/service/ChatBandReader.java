package com.ject.highfive.chat.service;

import java.util.Collection;
import java.util.Map;
import java.util.Set;

// 채팅이 밴드 소속을 묻는 창구. 지금은 임시 밴드(DummyChatBandReader)를 쓰고
// JECT-253에서 BandMemberRepository 기반 구현으로 바꾼다. 채팅 코드는 이 인터페이스만 쓴다
public interface ChatBandReader {

  // 사용자가 현재 속한 밴드 id
  Set<Long> findBandIds(Long userId);

  // 사용자가 이 밴드의 현재 대표자인지
  boolean isLeader(Long userId, Long bandId);

  // 밴드 이름·사진. 없는 밴드는 결과에 없다
  Map<Long, ChatBandSummary> findSummaries(Collection<Long> bandIds);
}
