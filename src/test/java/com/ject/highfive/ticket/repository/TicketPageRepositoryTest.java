package com.ject.highfive.ticket.repository;

import static org.assertj.core.api.Assertions.assertThat;

import com.ject.highfive.band.repository.BandRepository;
import com.ject.highfive.concert.entity.Concert;
import com.ject.highfive.concert.repository.ConcertRepository;
import com.ject.highfive.support.BandFixture;
import com.ject.highfive.support.ConcertFixture;
import com.ject.highfive.support.MySqlRepositoryTest;
import com.ject.highfive.support.TicketPageFixture;
import com.ject.highfive.ticket.entity.TicketPage;
import com.ject.highfive.ticket.entity.TicketPageStatus;
import jakarta.persistence.EntityManager;
import java.time.LocalDate;
import java.time.LocalDateTime;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.util.ReflectionTestUtils;

@MySqlRepositoryTest
class TicketPageRepositoryTest {

  @Autowired TicketPageRepository ticketPageRepository;
  @Autowired ConcertRepository concertRepository;
  @Autowired BandRepository bandRepository;
  @Autowired EntityManager entityManager;
  @Autowired JdbcTemplate jdbcTemplate;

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

  @Test
  @DisplayName("공연 날짜가 기준일 전이고 아직 파기하지 않은 페이지만 파기 대상이다")
  void findsPurgeTargets() {
    Long host = bandRepository.saveAndFlush(BandFixture.band()).getId();
    Long oldPage = savePage(host, LocalDate.of(2025, 12, 1), false);
    savePage(host, LocalDate.of(2026, 2, 1), false); // 기준일 이후 공연
    savePage(host, LocalDate.of(2025, 11, 1), true); // 이미 파기함

    assertThat(ticketPageRepository.findPurgeTargets(LocalDate.of(2026, 1, 1)))
        .extracting(TicketPageRepository.PurgeTarget::getTicketPageId)
        .containsExactly(oldPage);
  }

  private String rawAccountNumber(Long pageId) {
    return jdbcTemplate.queryForObject(
        "select account_number from ticket_pages where id = ?", String.class, pageId);
  }

  @Test
  @DisplayName("계좌번호는 DB에 암호문으로 저장되고 엔티티로는 원문으로 읽힌다")
  void accountNumberIsEncryptedAtRest() {
    Long id = ticketPageRepository.saveAndFlush(TicketPageFixture.ticketPage(concertId)).getId();
    entityManager.clear();

    assertThat(rawAccountNumber(id)).isNotEqualTo("12345678901234");
    assertThat(ticketPageRepository.findById(id).orElseThrow().getAccountNumber())
        .isEqualTo("12345678901234");
  }

  @Test
  @DisplayName("파기한 계좌번호도 암호문으로 저장되고 (파기됨)으로 읽힌다")
  void purgedAccountNumberIsReadable() {
    TicketPage page = TicketPageFixture.ticketPage(concertId);
    page.purgePersonalInfo(LocalDateTime.of(2026, 1, 1, 3, 30));
    Long id = ticketPageRepository.saveAndFlush(page).getId();
    entityManager.clear();

    assertThat(rawAccountNumber(id)).isNotEqualTo("(파기됨)");
    assertThat(ticketPageRepository.findById(id).orElseThrow().getAccountNumber())
        .isEqualTo("(파기됨)");
  }

  private Long savePage(Long hostBandId, LocalDate performDate, boolean purged) {
    Concert concert = ConcertFixture.concert(hostBandId);
    ReflectionTestUtils.setField(concert, "performDate", performDate);
    Long concertId = concertRepository.saveAndFlush(concert).getId();
    TicketPage page = TicketPageFixture.ticketPage(concertId);
    if (purged) {
      page.purgePersonalInfo(LocalDateTime.of(2026, 1, 1, 3, 30));
    }
    return ticketPageRepository.saveAndFlush(page).getId();
  }
}
