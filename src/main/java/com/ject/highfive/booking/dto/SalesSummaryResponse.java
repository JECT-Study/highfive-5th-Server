package com.ject.highfive.booking.dto;

import com.ject.highfive.booking.repository.BookingRepository.BandSum;
import com.ject.highfive.ticket.dto.ConcertSnapshot;
import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;
import java.util.Map;

// 팀별 집계 (#43). 금액은 입금 확인(입금 완료·입장) 기준. 전체 = 밴드별 합 + 선택 안함
public record SalesSummaryResponse(
    @Schema(description = "전체 팀") Amount total,
    @Schema(description = "참여 밴드별. 출연 순서대로, 신청이 없는 밴드도 0") List<BandAmount> bands,
    @Schema(description = "초대 밴드를 고르지 않은 관객") Amount none) {

  public static SalesSummaryResponse of(
      List<ConcertSnapshot.Team> teams, Map<Long, BandSum> paid, Map<Long, BandSum> canceled) {
    List<BandAmount> bands =
        teams.stream()
            .map(
                team ->
                    new BandAmount(
                        team.bandId(), team.bandName(), Amount.of(team.bandId(), paid, canceled)))
            .toList();
    Amount none = Amount.of(null, paid, canceled);
    Amount total = bands.stream().map(BandAmount::amount).reduce(none, Amount::plus);
    return new SalesSummaryResponse(total, bands, none);
  }

  public record BandAmount(Long bandId, String bandName, Amount amount) {}

  public record Amount(
      @Schema(description = "입금 확인 금액") long amount,
      @Schema(description = "입금 확인 뒤 취소된 매수") long canceledQuantity,
      @Schema(description = "입금 확인 뒤 취소된 금액") long canceledAmount) {

    static Amount of(Long bandId, Map<Long, BandSum> paid, Map<Long, BandSum> canceled) {
      BandSum paidSum = paid.get(bandId);
      BandSum canceledSum = canceled.get(bandId);
      return new Amount(
          paidSum == null ? 0 : paidSum.getAmount(),
          canceledSum == null ? 0 : canceledSum.getQuantity(),
          canceledSum == null ? 0 : canceledSum.getAmount());
    }

    Amount plus(Amount other) {
      return new Amount(
          amount + other.amount,
          canceledQuantity + other.canceledQuantity,
          canceledAmount + other.canceledAmount);
    }
  }
}
