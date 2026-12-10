package com.ject.highfive.report.mail;

import com.ject.highfive.report.entity.Report;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;

// SMTP(운영 Gmail)로 운영 이메일에 보낸다
@RequiredArgsConstructor
public class SmtpReportMailSender implements ReportMailSender {

  private final JavaMailSender mailSender;
  private final String from;
  private final String to;

  @Override
  public void send(Report report, List<String> evidence) {
    SimpleMailMessage message = new SimpleMailMessage();
    message.setFrom(from);
    message.setTo(to);
    message.setSubject(ReportMailFormat.subject(report));
    message.setText(ReportMailFormat.body(report, evidence));
    mailSender.send(message);
  }
}
