package com.ject.highfive.report.entity;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

// 신고 사유 (#60). 하나만 고른다. 기타는 내용을 직접 입력한다.
// 상수를 추가·변경하면 reports.reason enum 마이그레이션이 필요하다
@Getter
@RequiredArgsConstructor
public enum ReportReason {
  SPAM_AD("스팸, 광고"),
  ABUSE_HARASSMENT("욕설, 괴롭힘"),
  OBSCENE_VIOLENT("음란, 폭력"),
  IMPERSONATION("사칭"),
  ETC("기타");

  // 운영 메일에 쓰는 이름
  private final String label;
}
