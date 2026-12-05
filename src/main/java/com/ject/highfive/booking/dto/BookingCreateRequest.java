package com.ject.highfive.booking.dto;

import com.ject.highfive.booking.entity.Booking;
import com.ject.highfive.booking.entity.BookingPayType;
import com.ject.highfive.ticket.entity.TicketPage;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.time.LocalDateTime;

// 기능명세 #35, #36. 남은 수량·같은 번호·초대 밴드는 오류 코드가 따로라 서비스에서 본다
public record BookingCreateRequest(
    @Schema(description = "수량", example = "2")
        @NotNull(message = "수량은 필수입니다.")
        @Min(value = 1, message = "수량은 1 이상이어야 합니다.")
        Integer quantity,
    @Schema(description = "이름", example = "홍길동")
        @NotBlank(message = "이름은 필수입니다.")
        @Size(max = 20, message = "이름은 20자 이하여야 합니다.")
        String name,
    @Schema(description = "휴대폰 번호. 하이픈은 있어도 없어도 된다", example = "010-1234-5678")
        @NotBlank(message = "연락처는 필수입니다.")
        @Pattern(regexp = "^01[0-9]-?[0-9]{3,4}-?[0-9]{4}$", message = "휴대폰 번호 형식이 올바르지 않습니다.")
        String phone,
    @Schema(description = "입금 시점. 무료 공연은 무시한다", example = "ONLINE")
        @NotNull(message = "입금 시점을 골라 주세요.")
        BookingPayType payType,
    @Schema(description = "입금자명. \"이름과 같아요\"를 고르면 앱이 이름을 넣어 보낸다", example = "홍길동")
        @NotBlank(message = "입금자명은 필수입니다.")
        @Size(max = 20, message = "입금자명은 20자 이하여야 합니다.")
        String depositorName,
    @Schema(description = "초대 밴드 ID. null이면 선택 안함", nullable = true) Long invitedBandId,
    @Schema(description = "숫자 4자리 비밀번호", example = "1234")
        @NotNull(message = "비밀번호는 필수입니다.")
        @Pattern(regexp = "^[0-9]{4}$", message = "비밀번호는 숫자 4자리여야 합니다.")
        String password,
    @Schema(description = "비밀번호 확인", example = "1234") @NotNull(message = "비밀번호를 한 번 더 입력해 주세요.")
        String passwordConfirm,
    @Schema(description = "개인정보 수집·이용 동의 (필수)", example = "true")
        @NotNull(message = "개인정보 수집·이용에 동의해 주세요.")
        @AssertTrue(message = "개인정보 수집·이용에 동의해 주세요.")
        Boolean privacyAgreed) {

  public boolean passwordConfirmed() {
    return password.equals(passwordConfirm);
  }

  // 하이픈을 빼고 숫자만 저장해 010-1234-5678과 01012345678을 같은 번호로 본다
  public String normalizedPhone() {
    return phone.replace("-", "");
  }

  public Booking toEntity(TicketPage page, String passwordHash, LocalDateTime now) {
    return Booking.builder()
        .ticketPageId(page.getId())
        .name(name.strip())
        .phone(normalizedPhone())
        .passwordHash(passwordHash)
        .depositorName(depositorName.strip())
        .quantity(quantity)
        .price(page.getPrice())
        .invitedBandId(invitedBandId)
        .payType(payType)
        .appliedAt(now)
        .build();
  }
}
