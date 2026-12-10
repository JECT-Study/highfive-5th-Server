package com.ject.highfive.report.mail;

import com.ject.highfive.report.entity.Report;
import java.util.List;

// 운영 메일의 제목과 본문. 기획서 #60의 메일 항목을 그대로 적는다
public final class ReportMailFormat {

  private static final String NONE = "-";

  private ReportMailFormat() {}

  public static String subject(Report report) {
    return "[하이파이브 신고] " + report.getTargetType() + " " + report.getTargetId();
  }

  public static String body(Report report, List<String> evidence) {
    StringBuilder body = new StringBuilder();
    line(body, "신고 번호", report.getId());
    line(body, "대상 종류", report.getTargetType());
    line(body, "대상 ID", report.getTargetId());
    line(body, "피신고 밴드 ID", report.getReportedBandId());
    line(body, "사유", report.getReason().getLabel());
    line(body, "기타 입력 내용", report.getReasonDetail());
    line(body, "신고자 ID", report.getReporterUserId());
    line(body, "시각", report.getCreatedAt());
    if (!evidence.isEmpty()) {
      body.append("\n최근 메시지 (오래된 순)\n");
      evidence.forEach(item -> body.append(item).append('\n'));
    }
    return body.toString();
  }

  private static void line(StringBuilder body, String name, Object value) {
    body.append(name).append(": ").append(value == null ? NONE : value).append('\n');
  }
}
