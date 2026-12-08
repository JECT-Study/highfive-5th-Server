package com.ject.highfive.concert.service;

import com.ject.highfive.concert.repository.SetlistItemRepository;
import com.ject.highfive.ticket.entity.TicketPage;
import com.ject.highfive.ticket.repository.TicketPageRepository;
import com.ject.highfive.ticket.service.ConcertSnapshotMapper;
import java.time.LocalDate;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

// 공연이 끝나면 Spotify에서 받은 곡 정보를 지운다(D19). setlist_items와 티켓 페이지 스냅샷을 한 트랜잭션으로 묶어
// 한쪽만 지워진 채 남지 않게 한다. 지우는 것은 멱등이라 중간에 실패해도 다시 돌리면 된다.
// 끝난 공연의 기준은 Concert.hasEnded(today)와 같은 performDate < today다
@Service
@RequiredArgsConstructor
public class SetlistCleanupService {

  private final SetlistItemRepository setlistItemRepository;
  private final TicketPageRepository ticketPageRepository;
  private final ConcertSnapshotMapper concertSnapshotMapper;

  @Transactional
  public int deleteSearchedSongsOfEndedConcerts(LocalDate today) {
    int deleted = setlistItemRepository.deleteSearchedOfEndedConcerts(today);
    for (TicketPage page : ticketPageRepository.findEndedConcertPagesWithSearchedSongs(today)) {
      page.replaceConcertSnapshot(
          concertSnapshotMapper.withoutSearchedSongs(page.getConcertSnapshot()));
    }
    return deleted;
  }
}
