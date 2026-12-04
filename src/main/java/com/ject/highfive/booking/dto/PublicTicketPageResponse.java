package com.ject.highfive.booking.dto;

import com.ject.highfive.ticket.dto.ConcertSnapshot;
import com.ject.highfive.ticket.dto.TicketPageResponse;
import com.ject.highfive.ticket.entity.TicketPage;
import com.ject.highfive.ticket.entity.TicketPageStatus;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.LocalDateTime;
import java.util.List;

// 관객 공연 페이지 (#35). 링크만 알면 누구나 보므로 입금 계좌는 넣지 않고 신청 완료 응답에서만 준다
public record PublicTicketPageResponse(
    String slug,
    @Schema(description = "SELLING이 아니면 신청 버튼을 비활성화한다. 공연 시작이 지났으면 CLOSED") TicketPageStatus status,
    @Schema(description = "1장 가격. null이면 무료", nullable = true) Integer price,
    boolean free,
    @Schema(description = "남은 수량. 수량은 1 이상 이 값 이하로 고른다") int remainingCount,
    @Schema(description = "취소 마감 일시") LocalDateTime cancelDeadline,
    @Schema(description = "공연 소개. null이면 숨긴다", nullable = true) String intro,
    @Schema(description = "유의 사항. null이면 숨긴다", nullable = true) String notice,
    TicketPageResponse.Contact contact,
    @Schema(description = "공연 정보, 출연 순서와 셋리스트, 장소") ConcertSnapshot concert,
    @Schema(description = "초대 밴드 선택지. 출연 순서대로") List<InvitedBand> invitedBands) {

  public static PublicTicketPageResponse of(
      TicketPage page, ConcertSnapshot concert, long soldCount, LocalDateTime now) {
    return new PublicTicketPageResponse(
        page.getSlug(),
        page.currentStatus(concert.performStartAt(), now),
        page.getPrice(),
        page.isFree(),
        (int) Math.max(0, page.getSalesLimit() - soldCount),
        page.getCancelDeadline(),
        page.getIntro(),
        page.getNotice(),
        new TicketPageResponse.Contact(page.getContactPhone(), page.getContactLink()),
        concert,
        concert.teams().stream()
            .map(team -> new InvitedBand(team.bandId(), team.bandName()))
            .toList());
  }

  public record InvitedBand(Long bandId, String name) {}
}
