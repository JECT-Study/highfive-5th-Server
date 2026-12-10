package com.ject.highfive.report.mail;

import com.ject.highfive.report.entity.Report;
import java.util.List;
import lombok.extern.slf4j.Slf4j;

// 메일 설정이 없을 때 (로컬·테스트·앱 비밀번호를 넣기 전 dev). 신고는 DB에 있으므로 로그만 남긴다.
// 신고 내용은 로그에 남기지 않는다
@Slf4j
public class NoopReportMailSender implements ReportMailSender {

  @Override
  public void send(Report report, List<String> evidence) {
    log.info("신고 메일 설정이 없어 메일을 보내지 않았습니다. reportId={}", report.getId());
  }
}
