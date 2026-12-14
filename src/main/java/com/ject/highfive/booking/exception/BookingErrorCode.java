package com.ject.highfive.booking.exception;

import com.ject.highfive.global.exception.ErrorCode;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;

@Getter
@RequiredArgsConstructor
public enum BookingErrorCode implements ErrorCode {
  NOT_ACCEPTING(HttpStatus.CONFLICT, "BOOKING_001", "지금은 신청을 받지 않아요."),
  QUANTITY_EXCEEDED(HttpStatus.CONFLICT, "BOOKING_002", "남은 수량보다 많이 신청할 수 없어요."),
  ALREADY_BOOKED(HttpStatus.CONFLICT, "BOOKING_003", "이미 이 번호로 신청했어요. 내 티켓 조회에서 확인해 주세요."),
  PASSWORD_MISMATCH(HttpStatus.BAD_REQUEST, "BOOKING_004", "비밀번호가 일치하지 않아요. 다시 입력해 주세요."),
  INVALID_INVITED_BAND(HttpStatus.BAD_REQUEST, "BOOKING_005", "이 공연에 출연하는 밴드가 아니에요."),
  BOOKING_NOT_FOUND(HttpStatus.NOT_FOUND, "BOOKING_006", "예매 기록이 없어요."),
  LOOKUP_FAILED(HttpStatus.BAD_REQUEST, "BOOKING_007", "휴대폰 번호 또는 비밀번호가 맞지 않아요."),
  CANNOT_CANCEL(HttpStatus.CONFLICT, "BOOKING_008", "이미 입장했거나 취소한 티켓이에요."),
  CANCEL_DEADLINE_PASSED(HttpStatus.CONFLICT, "BOOKING_009", "취소 마감일이 지났어요. 주최자에게 문의하세요."),
  NOT_PAYMENT_PENDING(HttpStatus.CONFLICT, "BOOKING_010", "입금 대기 상태인 신청만 입금 확인할 수 있어요."),
  NOT_PAID(HttpStatus.CONFLICT, "BOOKING_011", "입금 확인 상태에서만 확인 취소할 수 있어요."),
  ALREADY_ENTERED(HttpStatus.CONFLICT, "BOOKING_012", "입장한 신청은 되돌릴 수 없어요."),
  NOT_CANCEL_PENDING(HttpStatus.CONFLICT, "BOOKING_013", "처리할 취소 건이 아니에요. 취소 완료는 되돌릴 수 없어요."),
  NO_BOOKING_FOR_PHONE(HttpStatus.NOT_FOUND, "BOOKING_014", "이 번호로 신청한 내역이 없어요."),
  VERIFICATION_EXPIRED(HttpStatus.BAD_REQUEST, "BOOKING_015", "인증번호가 만료됐어요. 다시 받아 주세요."),
  VERIFICATION_MISMATCH(HttpStatus.BAD_REQUEST, "BOOKING_016", "인증번호가 맞지 않아요."),
  VERIFICATION_LOCKED(
      HttpStatus.TOO_MANY_REQUESTS, "BOOKING_017", "인증번호를 3번 틀렸어요. 잠시 후 다시 시도해 주세요."),
  RESET_EXPIRED(HttpStatus.BAD_REQUEST, "BOOKING_018", "본인 인증이 만료됐어요. 처음부터 다시 해 주세요."),
  SMS_SEND_FAILED(
      HttpStatus.SERVICE_UNAVAILABLE, "BOOKING_019", "인증번호를 보내지 못했어요. 잠시 후 다시 시도해 주세요."),
  RESEND_TOO_SOON(HttpStatus.TOO_MANY_REQUESTS, "BOOKING_020", "인증번호는 1분 뒤에 다시 받을 수 있어요."),
  DAILY_LIMIT_EXCEEDED(
      HttpStatus.TOO_MANY_REQUESTS, "BOOKING_021", "오늘은 인증번호를 더 받을 수 없어요. 내일 다시 시도해 주세요."),
  LOOKUP_LOCKED(HttpStatus.TOO_MANY_REQUESTS, "BOOKING_022", "비밀번호를 5번 틀렸어요. 30분 뒤에 다시 시도해 주세요.");

  private final HttpStatus status;
  private final String code;
  private final String message;
}
