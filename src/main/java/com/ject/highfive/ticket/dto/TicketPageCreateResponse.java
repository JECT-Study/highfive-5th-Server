package com.ject.highfive.ticket.dto;

import com.ject.highfive.ticket.entity.TicketPage;
import io.swagger.v3.oas.annotations.media.Schema;

public record TicketPageCreateResponse(
    Long ticketPageId,
    @Schema(description = "관객 링크에 붙는 값. 전체 주소와 QR은 프론트가 만든다") String slug,
    @Schema(description = "이번 요청으로 만들었으면 true, 이미 있던 페이지면 false") boolean created) {

  public static TicketPageCreateResponse created(TicketPage page) {
    return new TicketPageCreateResponse(page.getId(), page.getSlug(), true);
  }

  public static TicketPageCreateResponse existing(TicketPage page) {
    return new TicketPageCreateResponse(page.getId(), page.getSlug(), false);
  }
}
