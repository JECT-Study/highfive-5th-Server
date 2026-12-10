package com.ject.highfive.report.entity;

// 신고 사유 (#60). 하나만 고른다. 기타는 내용을 직접 입력한다.
// 상수를 추가·변경하면 reports.reason enum 마이그레이션이 필요하다
public enum ReportReason {
  // 스팸, 광고
  SPAM_AD,
  // 욕설, 괴롭힘
  ABUSE_HARASSMENT,
  // 음란, 폭력
  OBSCENE_VIOLENT,
  // 사칭
  IMPERSONATION,
  // 기타 (직접 입력 100자)
  ETC
}
