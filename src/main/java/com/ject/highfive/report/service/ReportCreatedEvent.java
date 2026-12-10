package com.ject.highfive.report.service;

// 신고가 저장됐을 때. 커밋된 뒤 운영 메일을 보낸다 (ReportMailListener)
public record ReportCreatedEvent(Long reportId) {}
