package com.ject.highfive.chat.service;

import com.ject.highfive.chat.dto.ChatMessageListResponse;
import com.ject.highfive.chat.dto.ChatMessageResponse;
import com.ject.highfive.chat.dto.ChatMessageSendRequest;
import com.ject.highfive.chat.dto.ChatRoomDetailResponse;
import com.ject.highfive.chat.entity.ChatMessage;
import com.ject.highfive.chat.entity.ChatMessageSenderBand;
import com.ject.highfive.chat.entity.ChatRoom;
import com.ject.highfive.chat.entity.SystemMessageType;
import com.ject.highfive.chat.exception.ChatErrorCode;
import com.ject.highfive.chat.repository.ChatMessageRepository;
import com.ject.highfive.chat.repository.ChatMessageSenderBandRepository;
import com.ject.highfive.chat.repository.ChatRoomRepository;
import com.ject.highfive.global.exception.BusinessException;
import com.ject.highfive.moderation.service.BannedWordChecker;
import com.ject.highfive.user.entity.User;
import com.ject.highfive.user.repository.UserRepository;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

// 메시지 보내기·목록 (JECT-82). 실시간 전달(WebSocket)은 PR 5에서 붙인다
@Service
@RequiredArgsConstructor
public class ChatMessageService {

  private final ChatRoomRepository chatRoomRepository;
  private final ChatMessageRepository chatMessageRepository;
  private final ChatAccessChecker chatAccessChecker;
  private final UserRepository userRepository;
  private final ApplicationEventPublisher eventPublisher;
  private final ChatMessageSenderBandRepository chatMessageSenderBandRepository;
  private final ChatBandReader chatBandReader;
  private final BannedWordChecker bannedWordChecker;

  @Transactional
  public ChatMessageResponse send(Long roomId, Long userId, ChatMessageSendRequest request) {
    ChatRoom room = findRoom(roomId);
    List<Long> senderBandIds = chatAccessChecker.resolveSenderBands(room, userId);
    bannedWordChecker.check(request.content());
    // 대표 팀 하나는 기존 sender_band_id에도 남긴다 (이전 클라이언트 호환)
    // IDENTITY라 save에서 바로 INSERT되어 id와 생성 시각이 채워진다
    ChatMessage message =
        chatMessageRepository.save(
            ChatMessage.text(room, userId, senderBandIds.get(0), request.content()));
    chatMessageSenderBandRepository.saveAll(
        senderBandIds.stream()
            .map(bandId -> ChatMessageSenderBand.of(message.getId(), bandId))
            .toList());
    chatRoomRepository.updateLastMessage(room.getId(), message.getId(), message.getCreatedAt());
    Map<Long, ChatBandSummary> bands = chatBandReader.findSummaries(senderBandIds);
    ChatMessageResponse response =
        ChatMessageResponse.of(
            message,
            userRepository.findById(userId).orElse(null),
            null,
            senderBandIds.stream()
                .map(id -> ChatRoomDetailResponse.BandResponse.of(id, bands.get(id)))
                .toList());
    eventPublisher.publishEvent(new ChatMessageCreatedEvent(response));
    return response;
  }

  // pageSize는 컨트롤러가 1~100으로 맞춰 넘긴다
  @Transactional(readOnly = true)
  public ChatMessageListResponse list(Long roomId, Long userId, Long before, int pageSize) {
    ChatRoom room = findRoom(roomId);
    chatAccessChecker.checkReadable(room, userId);
    // 하나 더 읽어 다음 페이지가 있는지 본다
    PageRequest limit = PageRequest.of(0, pageSize + 1);
    List<ChatMessage> found =
        before == null
            ? chatMessageRepository.findByRoomIdOrderByIdDesc(roomId, limit)
            : chatMessageRepository.findByRoomIdAndIdLessThanOrderByIdDesc(roomId, before, limit);
    boolean hasNext = found.size() > pageSize;
    List<ChatMessage> page = hasNext ? found.subList(0, pageSize) : found;

    Map<Long, User> users = findUsers(page);

    Map<Long, List<ChatRoomDetailResponse.BandResponse>> senderBands = findSenderBands(page);

    List<ChatMessageResponse> messages =
        page.stream()
            .map(
                m ->
                    ChatMessageResponse.of(
                        m,
                        users.get(m.getSenderUserId()),
                        users.get(m.getSubjectUserId()),
                        senderBands.getOrDefault(m.getId(), List.of())))
            .toList();
    Long nextCursor = hasNext ? page.get(page.size() - 1).getId() : null;

    return new ChatMessageListResponse(messages, hasNext, nextCursor);
  }

  private ChatRoom findRoom(Long roomId) {
    return chatRoomRepository
        .findById(roomId)
        .orElseThrow(() -> new BusinessException(ChatErrorCode.ROOM_NOT_FOUND));
  }

  // 페이지의 보낸 사람·대상 회원(새 대표자 등)을 한 번에 읽는다. 시스템 메시지는 보낸 사람이 없다
  private Map<Long, User> findUsers(List<ChatMessage> messages) {
    List<Long> userIds =
        messages.stream()
            .flatMap(m -> Stream.of(m.getSenderUserId(), m.getSubjectUserId()))
            .filter(Objects::nonNull)
            .distinct()
            .toList();
    return userRepository.findAllById(userIds).stream()
        .collect(Collectors.toMap(User::getId, Function.identity()));
  }

  // 페이지 메시지들의 보낸 팀을 한 번에 읽는다. 시스템 메시지는 보낸 팀이 없다
  private Map<Long, List<ChatRoomDetailResponse.BandResponse>> findSenderBands(
      List<ChatMessage> messages) {
    if (messages.isEmpty()) {
      return Map.of();
    }
    List<ChatMessageSenderBand> rows =
        chatMessageSenderBandRepository.findAllByMessageIdIn(
            messages.stream().map(ChatMessage::getId).toList());
    Map<Long, ChatBandSummary> bands =
        chatBandReader.findSummaries(
            rows.stream().map(ChatMessageSenderBand::getBandId).distinct().toList());
    return rows.stream()
        .sorted(Comparator.comparing(ChatMessageSenderBand::getBandId))
        .collect(
            Collectors.groupingBy(
                ChatMessageSenderBand::getMessageId,
                Collectors.mapping(
                    row ->
                        ChatRoomDetailResponse.BandResponse.of(
                            row.getBandId(), bands.get(row.getBandId())),
                    Collectors.toList())));
  }

  // 수락·거절 안내 같은 시스템 메시지. 부른 쪽 트랜잭션 안에서 저장한다
  @Transactional
  public ChatMessageResponse saveSystem(ChatRoom room, SystemMessageType type) {
    ChatMessage message = chatMessageRepository.save(ChatMessage.system(room, type));
    chatRoomRepository.updateLastMessage(room.getId(), message.getId(), message.getCreatedAt());
    ChatMessageResponse response = ChatMessageResponse.of(message, null);
    eventPublisher.publishEvent(new ChatMessageCreatedEvent(response));
    return response;
  }

  // "대표자가 OO님으로 변경되었습니다". 부른 쪽 트랜잭션 안에서 저장하고, 커밋 뒤 구독자에게 보낸다
  @Transactional
  public ChatMessageResponse saveLeaderChanged(ChatRoom room, Long bandId, Long newLeaderUserId) {
    ChatMessage message =
        chatMessageRepository.save(ChatMessage.leaderChanged(room, bandId, newLeaderUserId));
    chatRoomRepository.updateLastMessage(room.getId(), message.getId(), message.getCreatedAt());
    ChatMessageResponse response =
        ChatMessageResponse.of(
            message, null, userRepository.findById(newLeaderUserId).orElse(null));
    eventPublisher.publishEvent(new ChatMessageCreatedEvent(response));
    return response;
  }
}
