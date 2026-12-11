package com.ject.highfive.ticket.entity;

import static org.assertj.core.api.Assertions.assertThat;

import com.ject.highfive.support.TicketPageFixture;
import java.time.LocalDateTime;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class TicketPageTest {
  @Test
  @DisplayName("개인정보를 지우면 계좌·문의처만 지우고 공연 정보와 거래 조건은 남긴다")
  void purgesPersonalInfo() {
    TicketPage page = TicketPageFixture.ticketPage(1L);
    LocalDateTime now = LocalDateTime.of(2026, 8, 2, 4, 0);

    page.purgePersonalInfo(now);

    assertThat(page.getAccountNumber()).isEqualTo("(파기됨)");
    assertThat(page.getAccountHolder()).isEqualTo("(파기됨)");
    assertThat(page.getContactPhone()).isNull();
    assertThat(page.getPrice()).isEqualTo(15000);
    assertThat(page.getConcertSnapshot()).isNotNull();
    assertThat(page.isPersonalInfoPurged()).isTrue();
  }
}
