package com.ject.highfive.chat.dummy;

import com.ject.highfive.chat.service.ChatBandReader;
import com.ject.highfive.chat.service.ChatBandSummary;
import com.ject.highfive.concert.dummy.DummyBand;
import com.ject.highfive.concert.dummy.DummyBandStore;
import java.util.Collection;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

// 임시 밴드 기준 구현. 공연(host_band_id)과 참여 팀(concert_teams.band_id)이 임시 밴드 id를 써서 채팅도 맞춘다.
// 임시 밴드에는 역할이 없어 멤버를 대표자로 본다 (밴드마다 멤버가 한 명).
// JECT-253에서 concert/dummy를 지우면 컴파일이 깨지도록 일부러 chat 패키지에 둔다. 그때 실제 구현으로 바꾼다
@Component
@RequiredArgsConstructor
public class DummyChatBandReader implements ChatBandReader {

  private final DummyBandStore dummyBandStore;

  @Override
  public Set<Long> findBandIds(Long userId) {
    return dummyBandStore.findBandIdsByUserId(userId);
  }

  @Override
  public boolean isLeader(Long userId, Long bandId) {
    return findBandIds(userId).contains(bandId);
  }

  @Override
  public Map<Long, ChatBandSummary> findSummaries(Collection<Long> bandIds) {
    return dummyBandStore.findAllByIds(bandIds).values().stream()
        .collect(Collectors.toMap(DummyBand::id, DummyChatBandReader::toSummary));
  }

  private static ChatBandSummary toSummary(DummyBand band) {
    return new ChatBandSummary(band.id(), band.name(), band.profileImageUrl());
  }
}
