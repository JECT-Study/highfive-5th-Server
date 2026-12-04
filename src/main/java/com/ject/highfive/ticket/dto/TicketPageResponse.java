package com.ject.highfive.ticket.dto;

import com.ject.highfive.ticket.entity.TicketPage;
import com.ject.highfive.ticket.entity.TicketPageStatus;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.LocalDateTime;

// 티켓관리 탭·판매 카드용 (#34). 신청 수·입금 확인 수·남은 자리는 매수(티켓 장수) 기준
public record TicketPageResponse(
    Long ticketPageId,
    String slug,
    @Schema(description = "공연 시작이 지났으면 CLOSED") TicketPageStatus status,
    @Schema(description = "자동 마감 시각(공연 시작)") LocalDateTime autoClosesAt,
    @Schema(description = "null이면 무료") Integer price,
    boolean free,
    int salesLimit,
    @Schema(description = "신청 매수 (취소 제외)") int appliedCount,
    @Schema(description = "입금 확인 매수 (입금 완료·입장). 현장 신청은 입장하면 들어간다") int paidCount,
    @Schema(description = "남은 매수 (판매 한도 - 신청 매수)") int remainingCount,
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
      AccountOwnerResponse accountOwner,
      int appliedCount,
      int paidCount) {
    LocalDateTime performStartAt = concert.performStartAt();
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
        Math.max(0, page.getSalesLimit() - appliedCount),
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
