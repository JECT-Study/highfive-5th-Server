package com.ject.highfive.global.exception;

import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;

@Getter
@RequiredArgsConstructor
public enum AuthErrorCode implements ErrorCode {
  TOKEN_MISSING(HttpStatus.UNAUTHORIZED, "AUTH_001", "인증 토큰이 없습니다."),
  // 앱은 이 코드일 때만 토큰 재발급을 시도한다
  TOKEN_EXPIRED(HttpStatus.UNAUTHORIZED, "AUTH_002", "인증 토큰이 만료되었습니다."),
  INVALID_TOKEN(HttpStatus.UNAUTHORIZED, "AUTH_003", "유효하지 않은 토큰입니다."),
  // 리프레시 토큰 만료·잘못됨·로그아웃됨·이미 쓴 토큰, 그리고 탈퇴했거나 없는 회원의 액세스 토큰
  // (인증 필터). 이름과 달리 "다시 로그인"이 필요한 경우 모두에 쓴다. 앱은 로그인 화면으로 보낸다
  REFRESH_TOKEN_INVALID(HttpStatus.UNAUTHORIZED, "AUTH_004", "다시 로그인해 주세요."),
  FORBIDDEN(HttpStatus.FORBIDDEN, "AUTH_005", "권한이 없습니다."),
  // 소셜 ID 토큰의 서명·iss·aud·만료 검증 실패
  SOCIAL_TOKEN_INVALID(HttpStatus.UNAUTHORIZED, "AUTH_006", "소셜 로그인 인증에 실패했습니다."),
  UNSUPPORTED_PROVIDER(HttpStatus.BAD_REQUEST, "AUTH_007", "지원하지 않는 로그인 방식입니다."),
  // 토큰 재발급 때 다른 기기에서 새로 로그인한 것을 알게 됨. 앱은 "다른 기기 로그인" 안내 후 로그인 화면
  LOGGED_IN_ELSEWHERE(HttpStatus.UNAUTHORIZED, "AUTH_008", "다른 기기에서 로그인되어 로그아웃되었습니다."),
  // 이용이 제한된 계정(기간 정지·영구 정지). data에 제한 사유·종료 시각·문의 이메일을 함께 내려준다
  USER_RESTRICTED(HttpStatus.FORBIDDEN, "AUTH_010", "이용이 제한된 계정입니다."),
  // 스토어 심사용 로그인의 아이디·비밀번호가 틀림. 없는 아이디·탈퇴 회원도 같은 코드로 알려 계정 유무를 숨긴다
  REVIEW_LOGIN_FAILED(HttpStatus.UNAUTHORIZED, "AUTH_011", "아이디 또는 비밀번호가 올바르지 않습니다.");

  private final HttpStatus status;
  private final String code;
  private final String message;
}
