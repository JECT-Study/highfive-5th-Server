package com.ject.highfive.report.mail;

import com.ject.highfive.report.entity.Report;
import com.ject.highfive.report.entity.ReportTargetType;
import java.util.List;

// 신고 대상별로 운영 메일에 덧붙일 내용. 각 도메인이 자기 대상만 구현한다 (채팅방: ChatReportEvidenceProvider)
public interface ReportEvidenceProvider {

  boolean supports(ReportTargetType targetType);

  List<String> evidence(Report report);
}
