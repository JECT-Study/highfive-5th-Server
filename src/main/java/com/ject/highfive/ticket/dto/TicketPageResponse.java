package com.ject.highfive.ticket.dto;

import com.ject.highfive.ticket.entity.TicketPage;
import com.ject.highfive.ticket.entity.TicketPageStatus;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.LocalDateTime;

// 티켓관리 탭·판매 카드용 (#34). 신청 수와 입금 확인 수는 신청 기능(JECT-103)이 생기면 채운다
public record TicketPageResponse(
    Long ticketPageId,
    String slug,
    @Schema(description = "공연 시작이 지났으면 CLOSED") TicketPageStatus status,
    @Schema(description = "자동 마감 시각(공연 시작)") LocalDateTime autoClosesAt,
    @Schema(description = "null이면 무료") Integer price,
    boolean free,
    int salesLimit,
    int appliedCount,
    int paidCount,
    int remainingCount,
    LocalDateTime cancelDeadline,
    Account account,
    Contact contact,
    String intro,
    String notice,
    @Schema(description = "계좌 주인. 주최 밴드에 대표자가 없으면 null", nullable = true)
        AccountOwnerResponse accountOwner,
    ConcertSnapshot concert,
    @Schema(description = "판매 관리(일시중지·마감·다시 만들기) 버튼을 보여줄지. 주최 대표자만 true") boolean canManage) {

  public static TicketPageResponse of(
      TicketPage page,
      ConcertSnapshot concert,
      LocalDateTime now,
      boolean canManage,
      AccountOwnerResponse accountOwner) {
    LocalDateTime performStartAt = concert.performStartAt();
    // TODO: 신청 테이블이 생기면 실제 값으로 바꾼다 (JECT-103)
    int appliedCount = 0;
    int paidCount = 0;
    return new TicketPageResponse(
        page.getId(),
        page.getSlug(),
        page.currentStatus(performStartAt, now),
        performStartAt,
        page.getPrice(),
        page.isFree(),
        page.getSalesLimit(),
        appliedCount,
        paidCount,
        page.getSalesLimit() - appliedCount,
        page.getCancelDeadline(),
        new Account(page.getBankName(), page.getAccountNumber(), page.getAccountHolder()),
        new Contact(page.getContactPhone(), page.getContactLink()),
        page.getIntro(),
        page.getNotice(),
        accountOwner,
        concert,
        canManage);
  }

  public record Account(String bankName, String accountNumber, String accountHolder) {}

  public record Contact(String phone, String link) {}
}
