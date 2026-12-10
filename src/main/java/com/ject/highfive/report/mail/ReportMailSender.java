package com.ject.highfive.report.mail;

import com.ject.highfive.report.entity.Report;
import java.util.List;

// 신고 운영 메일 발송. 설정이 있으면 SmtpReportMailSender, 없으면 NoopReportMailSender (ReportMailConfig)
public interface ReportMailSender {

  // evidence는 대상별로 덧붙일 내용 (채팅방은 최근 메시지 20개). 없으면 빈 목록
  void send(Report report, List<String> evidence);
}
