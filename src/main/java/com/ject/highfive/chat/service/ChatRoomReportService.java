package com.ject.highfive.chat.service;

import com.ject.highfive.chat.entity.ChatRoom;
import com.ject.highfive.chat.exception.ChatErrorCode;
import com.ject.highfive.chat.repository.ChatRoomRepository;
import com.ject.highfive.global.exception.BusinessException;
import com.ject.highfive.report.dto.ReportCreateRequest;
import com.ject.highfive.report.dto.ReportCreateResponse;
import com.ject.highfive.report.entity.Report;
import com.ject.highfive.report.repository.ReportRepository;
import com.ject.highfive.report.service.ReportCreatedEvent;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

// 채팅방 신고 (JECT-82, 기획서 #30·#60). 방을 볼 수 있는 사람이면 문의방·공연 채팅방 모두 신고할 수 있고,
// 같은 방에서 새 문제가 생길 수 있어 횟수 제한이 없다. 저장이 커밋되면 운영 메일을 보낸다 (ReportMailListener)
@Service
@RequiredArgsConstructor
public class ChatRoomReportService {

  private final ChatRoomRepository chatRoomRepository;
  private final ChatAccessChecker chatAccessChecker;
  private final ReportRepository reportRepository;
  private final ApplicationEventPublisher eventPublisher;

  @Transactional
  public ReportCreateResponse report(Long roomId, Long userId, ReportCreateRequest request) {
    ChatRoom room =
        chatRoomRepository
            .findById(roomId)
            .orElseThrow(() -> new BusinessException(ChatErrorCode.ROOM_NOT_FOUND));
    chatAccessChecker.checkReadable(room, userId);
    Report report =
        reportRepository.save(
            Report.chatRoom(
                userId,
                room.getId(),
                counterpartBandId(room, userId),
                request.reason(),
                request.detail(),
                room.getLastMessageId()));

    eventPublisher.publishEvent(new ReportCreatedEvent(report.getId()));

    return new ReportCreateResponse(report.getId());
  }

  // 문의방에서 신고한 사람 쪽이 아닌 밴드. 공연 채팅방이거나 두 밴드 모두에 속했으면 정하지 않는다
  private Long counterpartBandId(ChatRoom room, Long userId) {
    if (room.isConcertRoom()) {
      return null;
    }
    List<Long> myBandIds = chatAccessChecker.findMyBandIds(room, userId);
    List<Long> others = room.getBandIds().stream().filter(id -> !myBandIds.contains(id)).toList();
    return others.size() == 1 ? others.get(0) : null;
  }
}
