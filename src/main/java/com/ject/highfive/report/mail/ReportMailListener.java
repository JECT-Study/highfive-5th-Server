package com.ject.highfive.report.mail;

import com.ject.highfive.notification.config.NotificationAsyncConfig;
import com.ject.highfive.report.entity.Report;
import com.ject.highfive.report.repository.ReportRepository;
import com.ject.highfive.report.service.ReportCreatedEvent;
import java.util.List;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

// 신고가 커밋된 뒤 운영 메일을 보낸다 (#60). 신고 API가 메일 때문에 느려지지 않게 알림 스레드에서 보낸다.
// 실패해도 신고는 DB에 남아 운영자가 확인할 수 있으므로 기록만 남긴다 (다시 보내기는 하지 않는다)
@Slf4j
@Component
@RequiredArgsConstructor
public class ReportMailListener {

  private final ReportRepository reportRepository;
  private final List<ReportEvidenceProvider> evidenceProviders;
  private final ReportMailSender reportMailSender;

  @Async(NotificationAsyncConfig.EXECUTOR)
  @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
  public void onReportCreated(ReportCreatedEvent event) {
    try {
      reportRepository
          .findById(event.reportId())
          .ifPresent(report -> reportMailSender.send(report, evidenceOf(report)));
    } catch (RuntimeException e) {
      log.error("신고 메일을 보내지 못했습니다. reportId={}", event.reportId(), e);
    }
  }

  private List<String> evidenceOf(Report report) {
    return evidenceProviders.stream()
        .filter(provider -> provider.supports(report.getTargetType()))
        .findFirst()
        .map(provider -> provider.evidence(report))
        .orElse(List.of());
  }
}
