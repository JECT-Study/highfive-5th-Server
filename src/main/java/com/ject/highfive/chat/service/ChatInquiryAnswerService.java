package com.ject.highfive.chat.service;

import com.ject.highfive.chat.dto.ChatMessageResponse;
import com.ject.highfive.chat.entity.ChatRoom;
import com.ject.highfive.chat.entity.SystemMessageType;
import com.ject.highfive.chat.exception.ChatErrorCode;
import com.ject.highfive.chat.repository.ChatRoomRepository;
import com.ject.highfive.concert.entity.Concert;
import com.ject.highfive.concert.entity.ConcertTeam;
import com.ject.highfive.concert.exception.ConcertErrorCode;
import com.ject.highfive.concert.repository.ConcertRepository;
import com.ject.highfive.concert.repository.ConcertTeamRepository;
import com.ject.highfive.global.exception.BusinessException;
import java.time.Clock;
import java.time.LocalDate;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

// 문의 수락·거절 (JECT-82, 수락과 자동 합류). 공고를 올린 밴드의 현재 대표자만 할 수 있다
@Service
@RequiredArgsConstructor
public class ChatInquiryAnswerService {

  private final ChatRoomRepository chatRoomRepository;
  private final ConcertRepository concertRepository;
  private final ConcertTeamRepository concertTeamRepository;
  private final ChatAccessChecker chatAccessChecker;
  private final ChatMessageService chatMessageService;
  private final ApplicationEventPublisher eventPublisher;
  private final Clock clock;

  // 수락하면 문의한 밴드가 공연의 참여 팀이 된다. 모집 팀 수가 찼는지는 아직 보지 않는다 (기획 확인 후)
  @Transactional
  public ChatMessageResponse accept(Long roomId, Long userId) {
    ChatRoom room = findRoomForUpdate(roomId, userId);
    room.accept();
    // 공연 수정(모집 팀 수 확인)과 차례로 처리되도록 공연도 잠근다 (의사결정 D12)
    Concert concert =
        concertRepository
            .findByIdAndDeletedAtIsNull(room.getConcertId())
            .orElseThrow(() -> new BusinessException(ConcertErrorCode.CONCERT_NOT_FOUND));
    // 끝난 공연은 팀이 늘지 않는다 (#23). 예외로 트랜잭션이 롤백되어 위의 room.accept()도 취소된다
    concert.checkNotEnded(LocalDate.now(clock));
    concertTeamRepository
        .findByConcertIdAndBandId(concert.getId(), room.getInquirerBandId())
        .ifPresentOrElse(
            ConcertTeam::rejoin,
            () ->
                concertTeamRepository.save(
                    ConcertTeam.builder()
                        .concert(concert)
                        .bandId(room.getInquirerBandId())
                        .build()));
    openConcertRoom(concert.getId());

    eventPublisher.publishEvent(
        new ConcertTeamJoinedEvent(concert.getId(), room.getInquirerBandId(), userId));

    return chatMessageService.saveSystem(room, SystemMessageType.ACCEPTED);
  }

  // 공연 채팅방은 첫 팀이 합류할 때 만든다(주최 팀뿐인 공연은 대화 상대가 없다).
  // 위에서 공연을 잠갔으므로 같은 공연의 수락은 차례로 처리되어, 방이 두 번 만들어지지 않는다
  private void openConcertRoom(Long concertId) {
    if (chatRoomRepository.findByConcertRoomConcertId(concertId).isEmpty()) {
      chatRoomRepository.save(ChatRoom.concertRoom(concertId));
    }
  }

  @Transactional
  public ChatMessageResponse reject(Long roomId, Long userId) {
    ChatRoom room = findRoomForUpdate(roomId, userId);
    room.reject();
    return chatMessageService.saveSystem(room, SystemMessageType.REJECTED);
  }

  // 권한을 상태보다 먼저 본다. 대표자가 아니면 이미 답한 문의여도 403이다
  private ChatRoom findRoomForUpdate(Long roomId, Long userId) {
    ChatRoom room =
        chatRoomRepository
            .findForUpdateById(roomId)
            .orElseThrow(() -> new BusinessException(ChatErrorCode.ROOM_NOT_FOUND));
    chatAccessChecker.checkTargetLeader(room, userId);
    return room;
  }
}
