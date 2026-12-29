package com.ject.highfive.chat.service;

import java.util.Collection;
import java.util.Map;
import java.util.Set;

// 채팅이 밴드 소속을 묻는 창구. 구현은 BandMemberChatBandReader(실제 밴드).
// 권한 확인 테스트(ChatAccessCheckerTest)는 가짜 구현으로 바꿔 끼운다
public interface ChatBandReader {

  // 사용자가 현재 속한 밴드 id
  Set<Long> findBandIds(Long userId);

  // 사용자가 이 밴드의 현재 대표자인지
  boolean isLeader(Long userId, Long bandId);

  // 밴드 이름·사진. 없는 밴드는 결과에 없다
  Map<Long, ChatBandSummary> findSummaries(Collection<Long> bandIds);

  // 살아 있는 밴드인지 (밴드 프로필 문의의 대상 확인)
  boolean isActiveBand(Long bandId);

  // 이 밴드들 중 살아 있는 밴드 (공연 채팅방 상세의 참여 밴드)
  Set<Long> findActiveBandIds(Collection<Long> bandIds);

  // 밴드들의 지금 대표자 (새 메시지 푸시 받는 사람)
  Set<Long> findLeaderUserIds(Collection<Long> bandIds);

  // 밴드들의 지금 멤버 전원 (합류 알림 받는 사람). 두 밴드에 속한 사람은 한 번만
  Set<Long> findMemberUserIds(Collection<Long> bandIds);

  // 이 밴드들 중 사용자가 지금 대표자인 밴드 (메시지함의 문의방)
  Set<Long> findLeaderBandIds(Long userId, Collection<Long> bandIds);
}
