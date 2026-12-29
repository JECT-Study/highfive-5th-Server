package com.ject.highfive.chat.service;

import com.ject.highfive.band.exception.BandErrorCode;
import com.ject.highfive.chat.dto.BandInquiryCreateRequest;
import com.ject.highfive.chat.dto.ChatRoomDetailResponse;
import com.ject.highfive.chat.dto.ChatRoomDetailResponse.BandResponse;
import com.ject.highfive.chat.dto.ChatRoomSummaryResponse;
import com.ject.highfive.chat.dto.ChatRoomTab;
import com.ject.highfive.chat.dto.InquiryCreateRequest;
import com.ject.highfive.chat.dto.InquiryCreateResponse;
import com.ject.highfive.chat.entity.ChatMessage;
import com.ject.highfive.chat.entity.ChatRoom;
import com.ject.highfive.chat.entity.ChatRoomUserState;
import com.ject.highfive.chat.exception.ChatErrorCode;
import com.ject.highfive.chat.repository.ChatMessageRepository;
import com.ject.highfive.chat.repository.ChatRoomRepository;
import com.ject.highfive.chat.repository.ChatRoomUserStateRepository;
import com.ject.highfive.chat.repository.UnreadCount;
import com.ject.highfive.concert.entity.Concert;
import com.ject.highfive.concert.repository.ConcertRepository;
import com.ject.highfive.global.common.response.PageResponse;
import com.ject.highfive.global.exception.AuthErrorCode;
import com.ject.highfive.global.exception.BusinessException;
import com.ject.highfive.global.exception.ConstraintViolations;
import com.ject.highfive.moderation.repository.UserBlockRepository;
import com.ject.highfive.recruit.entity.RecruitPost;
import com.ject.highfive.recruit.exception.RecruitErrorCode;
import com.ject.highfive.recruit.repository.RecruitPostRepository;
import java.time.Clock;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

// 문의 채팅방 만들기(공고 문의·밴드 프로필 문의)·상세·메시지함 (JECT-82)
@Service
@RequiredArgsConstructor
public class ChatRoomService {

  private final ChatRoomRepository chatRoomRepository;
  private final RecruitPostRepository recruitPostRepository;
  private final ConcertRepository concertRepository;
  private final ChatBandReader chatBandReader;
  private final ChatAccessChecker chatAccessChecker;
  private final Clock clock;
  private final ChatMessageRepository chatMessageRepository;
  private final ChatRoomUserStateRepository chatRoomUserStateRepository;
  private final ChatRoomParticipants chatRoomParticipants;
  private final ChatLeavePolicy chatLeavePolicy;
  private final ApplicationEventPublisher eventPublisher;
  private final ChatBlockService chatBlockService;
  private final UserBlockRepository userBlockRepository;

  // 빈 IN ()은 쿼리 오류라, 대표자인 밴드가 없으면 어떤 밴드와도 맞지 않는 id를 넣는다
  private static final Set<Long> NO_BAND = Set.of(-1L);

  @Transactional
  public InquiryCreateResponse createInquiry(Long userId, InquiryCreateRequest request) {
    checkLeader(userId, request.bandId());

    // 이미 문의한 공고에 열린 방이 있으면 그 방으로 보낸다. 공고가 그 뒤에 마감·삭제됐어도 대화는 이어간다.
    // 나간 방(닫힌 방)은 찾지 않으므로 새 방을 만든다 (#22)
    Optional<ChatRoom> existing =
        chatRoomRepository.findByOpenRecruitPostIdAndInquirerBandId(
            request.recruitPostId(), request.bandId());

    if (existing.isPresent()) {
      checkNotBlocked(userId, existing.get().getTargetBandId());
      return reopen(existing.get(), userId);
    }

    RecruitPost post =
        recruitPostRepository
            .findWithConcertByIdAndDeletedAtIsNullAndConcertDeletedAtIsNull(request.recruitPostId())
            .orElseThrow(() -> new BusinessException(RecruitErrorCode.RECRUIT_POST_NOT_FOUND));

    if (post.isClosed(LocalDate.now(clock))) {
      throw new BusinessException(ChatErrorCode.POST_NOT_INQUIRABLE);
    }

    Concert concert = post.getConcert();

    checkNotBlocked(userId, concert.getHostBandId());
    // 같은 밴드끼리면 ChatRoom.inquiry가 CHAT_002를 던진다
    ChatRoom room =
        ChatRoom.inquiry(post.getId(), concert.getId(), concert.getHostBandId(), request.bandId());

    saveNew(room, ChatRoom.POST_INQUIRER_UNIQUE_CONSTRAINT);
    publishInquiryCreated(room, userId);

    return InquiryCreateResponse.created(room);
  }

  // 밴드 프로필에서 문의하기 (공고 없음, 수락·거절 없음). 문의하기 버튼은 항상 보이므로 마감 확인이 없다
  @Transactional
  public InquiryCreateResponse createBandInquiry(Long userId, BandInquiryCreateRequest request) {
    checkLeader(userId, request.bandId());

    checkNotBlocked(userId, request.targetBandId());

    // 이미 같은 밴드 프로필에 열린 방이 있으면 그 방으로 보낸다. 상대 밴드가 그 뒤에 삭제됐어도 대화는 남는다.
    // 나간 방(닫힌 방)은 찾지 않으므로 새 방을 만든다 (#22)
    Optional<ChatRoom> existing =
        chatRoomRepository.findByProfileTargetBandIdAndInquirerBandId(
            request.targetBandId(), request.bandId());
    if (existing.isPresent()) {
      return reopen(existing.get(), userId);
    }
    if (!chatBandReader.isActiveBand(request.targetBandId())) {
      throw new BusinessException(BandErrorCode.BAND_NOT_FOUND);
    }
    // 우리 밴드 프로필이면 ChatRoom.bandInquiry가 CHAT_002를 던진다
    ChatRoom room = ChatRoom.bandInquiry(request.targetBandId(), request.bandId());

    saveNew(room, ChatRoom.PROFILE_INQUIRER_UNIQUE_CONSTRAINT);
    publishInquiryCreated(room, userId);

    return InquiryCreateResponse.created(room);
  }

  @Transactional(readOnly = true)
  public ChatRoomDetailResponse getDetail(Long roomId, Long userId) {
    ChatRoom room =
        chatRoomRepository
            .findById(roomId)
            .orElseThrow(() -> new BusinessException(ChatErrorCode.ROOM_NOT_FOUND));
    return toDetail(room, userId);
  }

  // 합동공연 페이지의 공연 채팅 바로가기. 합류한 팀이 없어 방이 아직 없으면 CHAT_001
  @Transactional(readOnly = true)
  public ChatRoomDetailResponse getConcertRoom(Long concertId, Long userId) {
    ChatRoom room =
        chatRoomRepository
            .findByConcertRoomConcertId(concertId)
            .orElseThrow(() -> new BusinessException(ChatErrorCode.ROOM_NOT_FOUND));
    return toDetail(room, userId);
  }

  private ChatRoomDetailResponse toDetail(ChatRoom room, Long userId) {
    chatAccessChecker.checkReadable(room, userId);
    List<Long> participantBandIds = findDisplayedBandIds(room);
    Map<Long, ChatBandSummary> bands = chatBandReader.findSummaries(participantBandIds);
    String concertTitle =
        room.getConcertId() == null
            ? null
            : concertRepository.findById(room.getConcertId()).map(Concert::getTitle).orElse(null);

    Optional<ChatRoomUserState> myState =
        chatRoomUserStateRepository.findByRoomIdAndUserId(room.getId(), userId);

    return new ChatRoomDetailResponse(
        room.getId(),
        room.getType(),
        room.getInquiryStatus(),
        room.getRecruitPostId(),
        room.getConcertId(),
        concertTitle,
        bandOrNull(room.getTargetBandId(), bands),
        bandOrNull(room.getInquirerBandId(), bands),
        participantBandIds.stream().map(id -> BandResponse.of(id, bands.get(id))).toList(),
        chatAccessChecker.findMyBandIds(room, userId),
        chatAccessChecker.canWrite(room, userId),
        // 볼 수 있다면 우리 쪽은 나가지 않았으므로, 닫힌 방이면 상대가 나간 것이다
        room.isClosed(),
        chatAccessChecker.canAnswer(room, userId),
        chatLeavePolicy.canLeave(room),
        myState.map(ChatRoomUserState::getLastReadMessageId).orElse(null),
        myState.map(ChatRoomUserState::isMuted).orElse(false),
        chatBlockService.findBlockTarget(room, userId));
  }

  // 방 상세에 보여 줄 참여 밴드. 대표자가 탈퇴해 삭제된 밴드도 참여 팀 행은 남는데, 팀원이 없고
  // 밴드 프로필도 404라 공연 채팅방에서는 뺀다. 문의방은 상대가 누구였는지 남아야 하므로 그대로 둔다
  private List<Long> findDisplayedBandIds(ChatRoom room) {
    List<Long> bandIds = chatRoomParticipants.bandIdsOf(room);
    if (!room.isConcertRoom()) {
      return bandIds;
    }
    Set<Long> activeBandIds = chatBandReader.findActiveBandIds(bandIds);
    return bandIds.stream().filter(activeBandIds::contains).toList();
  }

  // 공연 채팅방에는 문의를 받은 밴드·문의한 밴드가 없다.
  // Map.of()는 get(null)에서 예외를 던지므로 id가 없으면 찾지 않는다
  private static BandResponse bandOrNull(Long bandId, Map<Long, ChatBandSummary> bands) {
    return bandId == null ? null : BandResponse.of(bandId, bands.get(bandId));
  }

  // 메시지함. 탭(전체·받은 문의·보낸 문의·공연 채팅)으로 거르고, 내가 나간 방은 나간 뒤 새 메시지가 없으면 뺀다.
  // 방마다 안 읽은 수를 함께 준다
  @Transactional(readOnly = true)
  public PageResponse<ChatRoomSummaryResponse> list(
      Long userId, ChatRoomTab tab, int page, int size) {
    PageRequest pageable = PageRequest.of(page - 1, size);

    Set<Long> myBandIds = chatBandReader.findBandIds(userId);

    // 문의방은 대표자인 밴드로만, 공연 채팅방은 속한 밴드 전부로 찾는다
    Set<Long> leaderBandIds = chatBandReader.findLeaderBandIds(userId, myBandIds);

    Page<ChatRoom> rooms =
        chatRoomRepository.findVisibleRooms(
            userId,
            leaderBandIds.isEmpty() ? NO_BAND : leaderBandIds,
            myBandIds,
            tab.includesReceived(),
            tab.includesSent(),
            tab.includesConcert(),
            pageable);

    List<ChatRoom> content = rooms.getContent();

    // 방마다 따로 조회하지 않고 페이지 단위로 한 번에 읽는다
    Map<Long, ChatMessage> lastMessages =
        chatMessageRepository
            .findAllById(
                content.stream().map(ChatRoom::getLastMessageId).filter(Objects::nonNull).toList())
            .stream()
            .collect(Collectors.toMap(ChatMessage::getId, Function.identity()));

    // 공연 제목과 공연 채팅방 나가기 판단(공연일)에 함께 쓴다
    Map<Long, Concert> concerts =
        concertRepository
            .findAllById(
                content.stream().map(ChatRoom::getConcertId).filter(Objects::nonNull).toList())
            .stream()
            .collect(Collectors.toMap(Concert::getId, Function.identity()));

    Map<Long, String> concertTitles =
        concerts.values().stream().collect(Collectors.toMap(Concert::getId, Concert::getTitle));

    Map<Long, ChatBandSummary> bands =
        chatBandReader.findSummaries(
            content.stream().flatMap(room -> room.getBandIds().stream()).distinct().toList());

    Map<Long, Long> unreadCounts = countUnread(content, userId);

    Set<Long> mutedRoomIds = findMutedRoomIds(content, userId);

    return PageResponse.from(
        rooms.map(
            room ->
                ChatRoomSummaryResponse.of(
                    room,
                    myBandIds,
                    bands,
                    concertTitles,
                    lastMessages,
                    unreadCounts,
                    !room.isConcertRoom()
                        || chatLeavePolicy.canLeaveConcertRoom(concerts.get(room.getConcertId())),
                    mutedRoomIds.contains(room.getId()))));
  }

  // WebSocket 구독(/topic/chat-rooms/{roomId}) 권한. REST 조회와 같은 기준(두 밴드의 멤버)
  @Transactional(readOnly = true)
  public void checkSubscribable(Long roomId, Long userId) {
    ChatRoom room =
        chatRoomRepository
            .findById(roomId)
            .orElseThrow(() -> new BusinessException(ChatErrorCode.ROOM_NOT_FOUND));
    chatAccessChecker.checkReadable(room, userId);
  }

  // 문의는 내가 대표자인 밴드로만 할 수 있다
  private void checkLeader(Long userId, Long bandId) {
    if (!chatBandReader.isLeader(userId, bandId)) {
      throw new BusinessException(AuthErrorCode.FORBIDDEN);
    }
  }

  // 차단한 사이에는 서로 새 문의를 보낼 수 없다 (#60). 문의를 받는 밴드의 지금 대표자와 비교한다.
  // 계정 단위라 그 밴드의 대표자가 바뀌면 막히지 않는다
  private void checkNotBlocked(Long userId, Long targetBandId) {
    for (Long leaderId : chatBandReader.findLeaderUserIds(List.of(targetBandId))) {
      if (userBlockRepository.existsByBlockerUserIdAndBlockedUserId(userId, leaderId)) {
        throw new BusinessException(ChatErrorCode.BLOCKED_TARGET);
      }
      if (userBlockRepository.existsByBlockerUserIdAndBlockedUserId(leaderId, userId)) {
        throw new BusinessException(ChatErrorCode.BLOCKED_BY_TARGET);
      }
    }
  }

  // 기존 문의방으로 보낸다. 내가 나간 방이었다면 메시지함에 다시 보이게 한다
  private InquiryCreateResponse reopen(ChatRoom room, Long userId) {
    chatRoomUserStateRepository
        .findByRoomIdAndUserId(room.getId(), userId)
        .ifPresent(ChatRoomUserState::returnToList);
    return InquiryCreateResponse.existing(room);
  }

  // 새 문의 알림은 방이 처음 생길 때 한 번만 보낸다 (기획 기준). 기존 방으로 다시 들어가면 보내지 않는다
  private void publishInquiryCreated(ChatRoom room, Long userId) {
    eventPublisher.publishEvent(
        new InquiryCreatedEvent(
            room.getId(), room.getTargetBandId(), room.getInquirerBandId(), userId));
  }

  // 기존 방 확인과 저장 사이에 같은 문의가 먼저 저장되면 UNIQUE에 걸린다. 다시 요청하면 기존 방을 돌려준다
  private void saveNew(ChatRoom room, String uniqueConstraint) {
    try {
      chatRoomRepository.saveAndFlush(room);
    } catch (DataIntegrityViolationException e) {
      if (ConstraintViolations.isViolationOf(e, uniqueConstraint)) {
        throw new BusinessException(ChatErrorCode.INQUIRY_CONFLICT);
      }
      throw e;
    }
  }

  // 페이지의 방별 안 읽은 수. 안 읽은 메시지가 없는 방은 결과에 없어 0으로 본다.
  // 페이지 범위를 넘으면 방이 없어 빈 IN ()이 되므로 쿼리하지 않는다
  private Map<Long, Long> countUnread(List<ChatRoom> rooms, Long userId) {
    if (rooms.isEmpty()) {
      return Map.of();
    }
    return chatMessageRepository
        .countUnreadByRoomIds(rooms.stream().map(ChatRoom::getId).toList(), userId)
        .stream()
        .collect(Collectors.toMap(UnreadCount::getRoomId, UnreadCount::getUnreadCount));
  }

  // 페이지에서 내가 알림을 끈 방. 페이지 범위를 넘으면 방이 없어 빈 IN ()이 되므로 쿼리하지 않는다
  private Set<Long> findMutedRoomIds(List<ChatRoom> rooms, Long userId) {
    if (rooms.isEmpty()) {
      return Set.of();
    }
    return chatRoomUserStateRepository.findMutedRoomIds(
        userId, rooms.stream().map(ChatRoom::getId).toList());
  }

  // 공연 채팅방 id. 합류한 팀이 없어 방이 아직 없으면 비어 있다
  @Transactional(readOnly = true)
  public Optional<Long> findConcertRoomId(Long concertId) {
    return chatRoomRepository.findByConcertRoomConcertId(concertId).map(ChatRoom::getId);
  }
}
