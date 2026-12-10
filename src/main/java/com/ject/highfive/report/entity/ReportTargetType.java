package com.ject.highfive.report.entity;

// 신고 대상 종류 (#60). 상수를 추가·변경하면 reports.target_type enum 마이그레이션이 필요하다
public enum ReportTargetType {
  CHAT_ROOM,
  BAND,
  RECRUIT_POST,
  FEED_POST,
  FEED_COMMENT
}
