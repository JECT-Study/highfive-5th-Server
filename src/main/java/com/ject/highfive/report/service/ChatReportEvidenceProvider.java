package com.ject.highfive.chat.service;

import com.ject.highfive.chat.entity.ChatMessage;
import com.ject.highfive.chat.entity.ChatMessageType;
import com.ject.highfive.chat.repository.ChatMessageRepository;
import com.ject.highfive.report.entity.Report;
import com.ject.highfive.report.entity.ReportTargetType;
import com.ject.highfive.report.mail.ReportEvidenceProvider;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Component;

// 채팅방 신고 메일의 최근 메시지 20개 (#60). 신고 시점의 마지막 메시지 이하에서 오래된 순으로.
// 메시지는 고치거나 지우지 않으므로 신고 당시와 같다
@Component
@RequiredArgsConstructor
public class ChatReportEvidenceProvider implements ReportEvidenceProvider {

  public static final int RECENT_MESSAGE_COUNT = 20;
  private static final DateTimeFormatter TIME_FORMAT =
      DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");

  private final ChatMessageRepository chatMessageRepository;

  @Override
  public boolean supports(ReportTargetType targetType) {
    return targetType == ReportTargetType.CHAT_ROOM;
  }

  @Override
  public List<String> evidence(Report report) {
    if (report.getChatLastMessageId() == null) {
      return List.of("(메시지 없음)");
    }
    List<ChatMessage> recent =
        new ArrayList<>(
            chatMessageRepository.findByRoomIdAndIdLessThanOrderByIdDesc(
                report.getTargetId(),
                report.getChatLastMessageId() + 1,
                PageRequest.of(0, RECENT_MESSAGE_COUNT)));
    Collections.reverse(recent);
    return recent.stream().map(ChatReportEvidenceProvider::line).toList();
  }

  private static String line(ChatMessage message) {
    String time = "[" + message.getCreatedAt().format(TIME_FORMAT) + "] ";
    if (message.getType() == ChatMessageType.SYSTEM) {
      return time + "(시스템) " + message.getSystemType();
    }
    return time
        + "회원 "
        + message.getSenderUserId()
        + " / 밴드 "
        + message.getSenderBandId()
        + ": "
        + message.getContent();
  }
}
