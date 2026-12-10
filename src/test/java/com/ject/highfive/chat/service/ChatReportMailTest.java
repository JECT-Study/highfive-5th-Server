package com.ject.highfive.chat.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;

import com.ject.highfive.band.repository.BandMemberRepository;
import com.ject.highfive.band.repository.BandRepository;
import com.ject.highfive.chat.dto.BandInquiryCreateRequest;
import com.ject.highfive.chat.dto.ChatMessageSendRequest;
import com.ject.highfive.report.dto.ReportCreateRequest;
import com.ject.highfive.report.entity.Report;
import com.ject.highfive.report.entity.ReportReason;
import com.ject.highfive.report.mail.ReportMailSender;
import com.ject.highfive.support.ChatParticipants;
import com.ject.highfive.user.repository.UserRepository;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

// 채팅방 신고가 커밋되면 운영 메일에 신고 시점의 최근 메시지 20개가 오래된 순으로 들어가는지 확인한다.
// 테스트 설정은 알림 스레드를 같은 스레드로 돌리므로(notification.async.enabled=false) 바로 결과를 본다
@SpringBootTest
class ChatReportMailTest {

  @Autowired ChatRoomService chatRoomService;
  @Autowired ChatMessageService chatMessageService;
  @Autowired ChatRoomReportService chatRoomReportService;
  @Autowired UserRepository userRepository;
  @Autowired BandRepository bandRepository;
  @Autowired BandMemberRepository bandMemberRepository;
  @MockitoBean ReportMailSender reportMailSender;

  @Test
  @DisplayName("채팅방 신고 메일에는 신고 시점의 최근 메시지 20개가 오래된 순으로 들어간다")
  void recentTwentyMessages() {
    ChatParticipants participants =
        ChatParticipants.create(userRepository, bandRepository, bandMemberRepository);
    Long roomId =
        chatRoomService
            .createBandInquiry(
                participants.inquirerUser(),
                new BandInquiryCreateRequest(participants.hostBand(), participants.inquirerBand()))
            .chatRoomId();
    for (int i = 1; i <= 21; i++) {
      chatMessageService.send(
          roomId, participants.inquirerUser(), new ChatMessageSendRequest("메시지" + i, null));
    }

    chatRoomReportService.report(
        roomId,
        participants.hostUser(),
        new ReportCreateRequest(ReportReason.ABUSE_HARASSMENT, null));
    // 신고 뒤의 메시지는 메일에 들어가지 않는다
    chatMessageService.send(
        roomId, participants.inquirerUser(), new ChatMessageSendRequest("신고 뒤", null));

    ArgumentCaptor<List<String>> evidence = ArgumentCaptor.captor();
    verify(reportMailSender).send(any(Report.class), evidence.capture());
    assertThat(evidence.getValue()).hasSize(ChatReportEvidenceProvider.RECENT_MESSAGE_COUNT);
    assertThat(evidence.getValue().get(0)).endsWith(": 메시지2");
    assertThat(evidence.getValue().get(19)).endsWith(": 메시지21");
  }
}
