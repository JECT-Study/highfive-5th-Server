package com.ject.highfive.ticket.dto;

import com.ject.highfive.global.common.validation.LinkPatterns;
import com.ject.highfive.ticket.entity.TicketPage;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.time.LocalDateTime;
import org.springframework.util.StringUtils;

// 기능명세 #32. 화면은 3단계지만 서버는 한 번에 받는다.
// 문의 채널 하나 이상, 취소 마감 범위는 오류 코드가 따로라 서비스에서 본다
public record TicketPageCreateRequest(
    @Schema(description = "티켓 1장 가격(원). null이면 무료 공연", example = "15000", nullable = true)
        @Positive(message = "티켓 가격은 1원 이상이어야 합니다.")
        Integer price,
    @Schema(description = "판매 수량 한도", example = "100")
        @NotNull(message = "판매 수량 한도는 필수입니다.")
        @Min(value = 1, message = "판매 수량 한도는 1 이상이어야 합니다.")
        Integer salesLimit,
    @Schema(description = "취소 마감 일시. null이면 공연 시작 시각", nullable = true)
        LocalDateTime cancelDeadline,
    @Schema(description = "입금 은행", example = "국민은행")
        @NotBlank(message = "입금 은행은 필수입니다.")
        @Size(max = 30, message = "입금 은행은 30자 이하여야 합니다.")
        String bankName,
    @Schema(description = "입금 계좌번호 (숫자와 -)", example = "123456-01-234567")
        @NotBlank(message = "입금 계좌는 필수입니다.")
        @Size(max = 30, message = "입금 계좌는 30자 이하여야 합니다.")
        @Pattern(regexp = "^[0-9-]+$", message = "입금 계좌는 숫자와 -만 입력할 수 있습니다.")
        String accountNumber,
    @Schema(description = "예금주", example = "홍길동")
        @NotBlank(message = "예금주는 필수입니다.")
        @Size(max = 30, message = "예금주는 30자 이하여야 합니다.")
        String accountHolder,
    @Schema(description = "문의 전화번호. 링크와 둘 중 하나 이상", example = "010-1234-5678", nullable = true)
        @Pattern(regexp = "^(?:|[0-9-]{8,20})$", message = "전화번호 형식이 올바르지 않습니다.")
        String contactPhone,
    @Schema(description = "문의 링크(오픈채팅, SNS 등)", nullable = true)
        @Size(max = 500, message = "문의 링크는 500자 이하여야 합니다.")
        @Pattern(regexp = LinkPatterns.OPTIONAL_LINK, message = "문의 링크 형식이 올바르지 않습니다.")
        String contactLink,
    @Schema(description = "공연 소개. 비우면 관객 화면에서 숨김", nullable = true)
        @Size(max = 2000, message = "공연 소개는 2000자 이하여야 합니다.")
        String intro,
    @Schema(description = "유의 사항", nullable = true)
        @Size(max = 2000, message = "유의 사항은 2000자 이하여야 합니다.")
        String notice,
    @Schema(description = "환불 규정과 티켓 안내를 확인했는지 (#32 3단계)", example = "true")
        @NotNull(message = "환불 규정과 티켓 안내를 확인해 주세요.")
        @AssertTrue(message = "환불 규정과 티켓 안내를 확인해 주세요.")
        Boolean policyConfirmed) {

  public boolean hasContact() {
    return StringUtils.hasText(contactPhone) || StringUtils.hasText(contactLink);
  }

  public TicketPage toEntity(
      Long concertId,
      String slug,
      LocalDateTime resolvedCancelDeadline,
      String concertSnapshot,
      Long userId) {
    return TicketPage.builder()
        .concertId(concertId)
        .slug(slug)
        .price(price)
        .salesLimit(salesLimit)
        .cancelDeadline(resolvedCancelDeadline)
        .bankName(bankName.strip())
        .accountNumber(accountNumber.strip())
        .accountHolder(accountHolder.strip())
        .contactPhone(blankToNull(contactPhone))
        .contactLink(blankToNull(contactLink))
        .intro(blankToNull(intro))
        .notice(blankToNull(notice))
        .concertSnapshot(concertSnapshot)
        .createdBy(userId)
        .build();
  }

  // 빈 문자열은 입력하지 않은 것으로 본다. 관객 화면은 null이면 그 칸을 숨긴다 (#32)
  private static String blankToNull(String value) {
    return StringUtils.hasText(value) ? value.strip() : null;
  }
}
