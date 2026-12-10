package com.ject.highfive.chat.exception;

import com.ject.highfive.global.exception.ErrorCode;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;

@Getter
@RequiredArgsConstructor
public enum ChatErrorCode implements ErrorCode {
  ROOM_NOT_FOUND(HttpStatus.NOT_FOUND, "CHAT_001", "채팅방을 찾을 수 없습니다."),
  SAME_BAND_INQUIRY(HttpStatus.BAD_REQUEST, "CHAT_002", "우리 밴드에는 문의할 수 없습니다."),
  ALREADY_ANSWERED(HttpStatus.CONFLICT, "CHAT_003", "이미 수락 또는 거절한 문의입니다."),
  POST_NOT_INQUIRABLE(HttpStatus.BAD_REQUEST, "CHAT_004", "문의할 수 없는 공고입니다."),
  // 같은 공고에 같은 밴드의 문의가 동시에 들어옴. 다시 요청하면 기존 방을 돌려준다
  INQUIRY_CONFLICT(HttpStatus.CONFLICT, "CHAT_006", "문의를 처리하는 중입니다. 다시 시도해 주세요."),
  // 읽음 처리에 다른 방의 메시지(또는 없는 메시지)를 보냄
  MESSAGE_NOT_IN_ROOM(HttpStatus.BAD_REQUEST, "CHAT_007", "이 채팅방의 메시지가 아닙니다."),
  // 공고 문의가 아닌 방(밴드 프로필 문의, 공연 채팅방)에는 수락·거절이 없다
  NOT_ANSWERABLE(HttpStatus.BAD_REQUEST, "CHAT_008", "수락·거절할 수 없는 문의입니다."),
  // 공연 채팅방은 공연일이 끝난(23:59가 지난) 뒤에만 나갈 수 있다. 공연일이 미정이면 나갈 수 없다
  CONCERT_ROOM_NOT_LEAVABLE(HttpStatus.BAD_REQUEST, "CHAT_009", "공연이 끝난 뒤에 나갈 수 있어요."),
  // 차단은 문의 채팅방에서만 할 수 있다. 공연 채팅방은 신고만 (#60)
  NOT_BLOCKABLE_ROOM(HttpStatus.BAD_REQUEST, "CHAT_010", "공연 채팅방은 차단할 수 없어요."),
  // 상대 밴드에 대표자가 없거나(탈퇴·밴드 삭제) 내가 두 밴드 모두에 속한 경우
  BLOCK_TARGET_NOT_FOUND(HttpStatus.BAD_REQUEST, "CHAT_011", "차단할 수 없는 상대예요."),
  BLOCKED_TARGET(HttpStatus.FORBIDDEN, "CHAT_012", "차단한 상대에게는 문의할 수 없어요."),
  BLOCKED_BY_TARGET(HttpStatus.FORBIDDEN, "CHAT_013", "문의를 보낼 수 없어요."),
  // 문의방에서 상대가 나가 보내기·수락·거절을 할 수 없다 (#22). 다시 문의하면 새 채팅방이 생긴다
  COUNTERPART_LEFT(HttpStatus.CONFLICT, "CHAT_014", "상대가 채팅방을 나갔어요.");

  private final HttpStatus status;
  private final String code;
  private final String message;
}
