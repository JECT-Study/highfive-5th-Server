package com.ject.highfive.chat.dto;

import com.ject.highfive.chat.dto.ChatRoomDetailResponse.BandResponse;
import com.ject.highfive.chat.entity.ChatMessage;
import com.ject.highfive.chat.entity.ChatMessageType;
import com.ject.highfive.chat.entity.ChatRoom;
import com.ject.highfive.chat.entity.ChatRoomType;
import com.ject.highfive.chat.entity.InquiryStatus;
import com.ject.highfive.chat.entity.SystemMessageType;
import com.ject.highfive.chat.service.ChatBandSummary;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.LocalDateTime;
import java.util.Map;
import java.util.Set;

// 메시지함 목록의 한 항목
public record ChatRoomSummaryResponse(
    Long chatRoomId,
    ChatRoomType type,
    @Schema(description = "RECEIVED 받은 문의, SENT 보낸 문의. 공연 채팅방은 null") ChatRoomDirection direction,
    InquiryStatus inquiryStatus,
    Long concertId,
    String concertTitle,
    @Schema(description = "상대 밴드. 공연 채팅방은 null(참여 팀이 여럿)") BandResponse counterpartBand,
    @Schema(description = "마지막 메시지. 아직 없으면 null") LastMessage lastMessage,
    @Schema(description = "정렬 기준 시각 (마지막 메시지, 없으면 방을 만든 시각)") LocalDateTime lastActivityAt,
    @Schema(description = "안 읽은 메시지 수 (내가 보낸 메시지 제외, 시스템 메시지 포함)") long unreadCount,
    @Schema(description = "목록에서 밀어서 나가기를 보여 줄지. 공연 채팅방은 공연이 끝난 뒤에만 true") boolean canLeave,
    @Schema(description = "내가 이 방의 알림을 껐는지. true면 이름 옆 알림 꺼짐 표시, 안 읽은 수 회색") boolean muted) {

  public record LastMessage(
      Long messageId,
      ChatMessageType type,
      @Schema(description = "시스템 메시지 종류. 문구는 클라이언트가 만든다") SystemMessageType systemType,
      String content,
      LocalDateTime createdAt) {

    static LastMessage from(ChatMessage message) {
      if (message == null) {
        return null;
      }
      return new LastMessage(
          message.getId(),
          message.getType(),
          message.getSystemType(),
          message.getContent(),
          message.getCreatedAt());
    }
  }

  // 양쪽 밴드에 모두 속한 사용자는 받은 문의로 본다 (수락·거절할 수 있는 쪽).
  // 공연 채팅방은 받은·보낸 구분과 상대 밴드가 없고 공연 제목으로 표시한다
  public static ChatRoomSummaryResponse of(
      ChatRoom room,
      Set<Long> myBandIds,
      Map<Long, ChatBandSummary> bands,
      Map<Long, String> concertTitles,
      Map<Long, ChatMessage> lastMessages,
      Map<Long, Long> unreadCounts,
      boolean canLeave,
      boolean muted) {
    LocalDateTime lastActivityAt =
        room.getLastMessageAt() != null ? room.getLastMessageAt() : room.getCreatedAt();
    if (room.isConcertRoom()) {
      return new ChatRoomSummaryResponse(
          room.getId(),
          room.getType(),
          null,
          room.getInquiryStatus(),
          room.getConcertId(),
          concertTitles.get(room.getConcertId()),
          null,
          LastMessage.from(lastMessages.get(room.getLastMessageId())),
          lastActivityAt,
          unreadCounts.getOrDefault(room.getId(), 0L),
          canLeave,
          muted);
    }
    boolean received = myBandIds.contains(room.getTargetBandId());
    Long counterpartBandId = received ? room.getInquirerBandId() : room.getTargetBandId();
    return new ChatRoomSummaryResponse(
        room.getId(),
        room.getType(),
        received ? ChatRoomDirection.RECEIVED : ChatRoomDirection.SENT,
        room.getInquiryStatus(),
        room.getConcertId(),
        concertTitles.get(room.getConcertId()),
        BandResponse.of(counterpartBandId, bands.get(counterpartBandId)),
        LastMessage.from(lastMessages.get(room.getLastMessageId())),
        lastActivityAt,
        unreadCounts.getOrDefault(room.getId(), 0L),
        canLeave,
        muted);
  }
}
