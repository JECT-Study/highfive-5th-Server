package com.ject.highfive.ticket.exception;

import com.ject.highfive.global.exception.ErrorCode;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;

@Getter
@RequiredArgsConstructor
public enum TicketErrorCode implements ErrorCode {
  TICKET_PAGE_NOT_FOUND(HttpStatus.NOT_FOUND, "TICKET_001", "티켓 신청 페이지가 없습니다."),
  PERFORM_SCHEDULE_REQUIRED(HttpStatus.BAD_REQUEST, "TICKET_002", "공연 날짜와 시작 시간을 먼저 정해 주세요."),
  PERFORM_ALREADY_STARTED(HttpStatus.BAD_REQUEST, "TICKET_003", "이미 시작한 공연은 티켓을 열 수 없습니다."),
  CONTACT_REQUIRED(HttpStatus.BAD_REQUEST, "TICKET_004", "문의 채널은 전화번호와 링크 중 하나 이상 입력해 주세요."),
  CANCEL_DEADLINE_AFTER_PERFORM_START(
      HttpStatus.BAD_REQUEST, "TICKET_005", "취소 마감 일시는 공연 시작 이후로 고를 수 없습니다."),
  CANCEL_DEADLINE_PAST(HttpStatus.BAD_REQUEST, "TICKET_006", "취소 마감 일시는 지난 시각으로 고를 수 없습니다."),
  INVALID_STATUS_TRANSITION(HttpStatus.CONFLICT, "TICKET_007", "지금 판매 상태에서는 할 수 없는 작업입니다."),
  NOT_PARTICIPANT_MEMBER(HttpStatus.BAD_REQUEST, "TICKET_008", "참여 팀 멤버만 계좌 주인으로 지정할 수 있습니다.");

  private final HttpStatus status;
  private final String code;
  private final String message;
}
