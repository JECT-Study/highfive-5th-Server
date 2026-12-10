package com.ject.highfive.report.config;

import com.ject.highfive.report.mail.NoopReportMailSender;
import com.ject.highfive.report.mail.ReportMailSender;
import com.ject.highfive.report.mail.SmtpReportMailSender;
import java.util.Properties;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.mail.javamail.JavaMailSenderImpl;

// 보내는 계정·비밀번호·받는 주소가 모두 있으면 SMTP로 보내고, 하나라도 비면 로그만 남긴다 (FCM 푸시와 같은 방식)
@Slf4j
@Configuration
public class ReportMailConfig {

  // 메일 서버가 응답하지 않을 때 알림 스레드를 오래 잡지 않는다
  private static final String TIMEOUT_MILLIS = "5000";

  @Bean
  public ReportMailSender reportMailSender(
      @Value("${report.mail.host:smtp.gmail.com}") String host,
      @Value("${report.mail.port:587}") int port,
      @Value("${report.mail.username:}") String username,
      @Value("${report.mail.password:}") String password,
      @Value("${report.mail.to:}") String to) {
    if (username.isBlank() || password.isBlank() || to.isBlank()) {
      log.info("신고 운영 메일 설정이 없어 신고 메일을 보내지 않습니다 (신고는 DB에 저장됩니다)");
      return new NoopReportMailSender();
    }
    JavaMailSenderImpl mailSender = new JavaMailSenderImpl();
    mailSender.setHost(host);
    mailSender.setPort(port);
    mailSender.setUsername(username);
    mailSender.setPassword(password);
    mailSender.setDefaultEncoding("UTF-8");
    Properties properties = mailSender.getJavaMailProperties();
    properties.put("mail.smtp.auth", "true");
    properties.put("mail.smtp.starttls.enable", "true");
    properties.put("mail.smtp.connectiontimeout", TIMEOUT_MILLIS);
    properties.put("mail.smtp.timeout", TIMEOUT_MILLIS);
    properties.put("mail.smtp.writetimeout", TIMEOUT_MILLIS);
    return new SmtpReportMailSender(mailSender, username, to);
  }
}
