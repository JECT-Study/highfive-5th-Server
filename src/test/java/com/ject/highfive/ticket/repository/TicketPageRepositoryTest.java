package com.ject.highfive.ticket.repository;

import static org.assertj.core.api.Assertions.assertThat;

import com.ject.highfive.band.repository.BandRepository;
import com.ject.highfive.concert.repository.ConcertRepository;
import com.ject.highfive.support.BandFixture;
import com.ject.highfive.support.ConcertFixture;
import com.ject.highfive.support.MySqlRepositoryTest;
import com.ject.highfive.support.TicketPageFixture;
import com.ject.highfive.ticket.entity.TicketPage;
import com.ject.highfive.ticket.entity.TicketPageStatus;
import java.time.LocalDateTime;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

@MySqlRepositoryTest
class TicketPageRepositoryTest {

  @Autowired TicketPageRepository ticketPageRepository;
  @Autowired ConcertRepository concertRepository;
  @Autowired BandRepository bandRepository;

  private Long concertId;

  @BeforeEach
  void saveConcert() {
    Long host = bandRepository.saveAndFlush(BandFixture.band()).getId();
    concertId = concertRepository.saveAndFlush(ConcertFixture.concert(host)).getId();
  }

  @Test
  @DisplayName("저장하면 판매 중이고 만든 사람이 계좌 주인이다")
  void savesAsSellingWithCreatorAsAccountOwner() {
    TicketPage saved = ticketPageRepository.saveAndFlush(TicketPageFixture.ticketPage(concertId));

    assertThat(saved.getStatus()).isEqualTo(TicketPageStatus.SELLING);
    assertThat(saved.getAccountOwnerUserId()).isEqualTo(saved.getCreatedBy());
    assertThat(saved.isActive()).isTrue();
  }

  @Test
  @DisplayName("공연 id와 slug로 활성 페이지를 찾는다")
  void findsActivePageByConcertAndSlug() {
    TicketPage saved = ticketPageRepository.saveAndFlush(TicketPageFixture.ticketPage(concertId));

    assertThat(ticketPageRepository.findByConcertIdAndDeactivatedAtIsNull(concertId))
        .contains(saved);
    assertThat(ticketPageRepository.findBySlugAndDeactivatedAtIsNull(saved.getSlug()))
        .contains(saved);
  }

  @Test
  @DisplayName("비활성화한 페이지는 공연 id와 slug로 찾지 못한다")
  void doesNotFindDeactivatedPage() {
    TicketPage saved = ticketPageRepository.saveAndFlush(TicketPageFixture.ticketPage(concertId));
    saved.deactivate(LocalDateTime.of(2026, 1, 10, 12, 0));
    ticketPageRepository.saveAndFlush(saved);

    assertThat(ticketPageRepository.findByConcertIdAndDeactivatedAtIsNull(concertId)).isEmpty();
    assertThat(ticketPageRepository.findBySlugAndDeactivatedAtIsNull(saved.getSlug())).isEmpty();
  }
}
