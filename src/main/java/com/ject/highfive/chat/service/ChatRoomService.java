package com.ject.highfive.chat.service;

import com.ject.highfive.chat.dto.ChatRoomDetailResponse;
import com.ject.highfive.chat.dto.ChatRoomDetailResponse.BandResponse;
import com.ject.highfive.chat.dto.InquiryCreateRequest;
import com.ject.highfive.chat.dto.InquiryCreateResponse;
import com.ject.highfive.chat.entity.ChatRoom;
import com.ject.highfive.chat.exception.ChatErrorCode;
import com.ject.highfive.chat.repository.ChatRoomRepository;
import com.ject.highfive.concert.entity.Concert;
import com.ject.highfive.concert.repository.ConcertRepository;
import com.ject.highfive.global.exception.AuthErrorCode;
import com.ject.highfive.global.exception.BusinessException;
import com.ject.highfive.global.exception.ConstraintViolations;
import com.ject.highfive.recruit.entity.RecruitPost;
import com.ject.highfive.recruit.exception.RecruitErrorCode;
import com.ject.highfive.recruit.repository.RecruitPostRepository;
import java.time.Clock;
import java.time.LocalDate;
import java.util.Map;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

// 문의 채팅방 만들기·상세 (JECT-82)
@Service
@RequiredArgsConstructor
public class ChatRoomService {

  private final ChatRoomRepository chatRoomRepository;
  private final RecruitPostRepository recruitPostRepository;
  private final ConcertRepository concertRepository;
  private final ChatBandReader chatBandReader;
  private final ChatAccessChecker chatAccessChecker;
  private final Clock clock;

  @Transactional
  public InquiryCreateResponse createInquiry(Long userId, InquiryCreateRequest request) {
    // 문의는 내가 대표자인 밴드로만 할 수 있다
    if (!chatBandReader.isLeader(userId, request.bandId())) {
      throw new BusinessException(AuthErrorCode.FORBIDDEN);
    }
    // 이미 문의한 공고면 기존 방으로 보낸다. 공고가 그 뒤에 마감·삭제됐어도 대화는 이어간다
    Optional<ChatRoom> existing =
        chatRoomRepository.findByRecruitPostIdAndInquirerBandId(
            request.recruitPostId(), request.bandId());
    if (existing.isPresent()) {
      return InquiryCreateResponse.existing(existing.get());
    }
    RecruitPost post =
        recruitPostRepository
            .findWithConcertByIdAndDeletedAtIsNullAndConcertDeletedAtIsNull(request.recruitPostId())
            .orElseThrow(() -> new BusinessException(RecruitErrorCode.RECRUIT_POST_NOT_FOUND));
    if (post.isClosed(LocalDate.now(clock))) {
      throw new BusinessException(ChatErrorCode.POST_NOT_INQUIRABLE);
    }
    Concert concert = post.getConcert();
    // 같은 밴드끼리면 ChatRoom.inquiry가 CHAT_002를 던진다
    ChatRoom room =
        ChatRoom.inquiry(post.getId(), concert.getId(), concert.getHostBandId(), request.bandId());
    try {
      // 위 확인과 저장 사이에 같은 문의가 먼저 저장되면 UNIQUE에 걸린다
      chatRoomRepository.saveAndFlush(room);
    } catch (DataIntegrityViolationException e) {
      if (ConstraintViolations.isViolationOf(e, ChatRoom.POST_INQUIRER_UNIQUE_CONSTRAINT)) {
        throw new BusinessException(ChatErrorCode.INQUIRY_CONFLICT);
      }
      throw e;
    }
    return InquiryCreateResponse.created(room);
  }

  @Transactional(readOnly = true)
  public ChatRoomDetailResponse getDetail(Long roomId, Long userId) {
    ChatRoom room =
        chatRoomRepository
            .findById(roomId)
            .orElseThrow(() -> new BusinessException(ChatErrorCode.ROOM_NOT_FOUND));
    chatAccessChecker.checkReadable(room, userId);
    Map<Long, ChatBandSummary> bands = chatBandReader.findSummaries(room.getBandIds());
    String concertTitle =
        room.getConcertId() == null
            ? null
            : concertRepository.findById(room.getConcertId()).map(Concert::getTitle).orElse(null);
    return new ChatRoomDetailResponse(
        room.getId(),
        room.getType(),
        room.getInquiryStatus(),
        room.getRecruitPostId(),
        room.getConcertId(),
        concertTitle,
        BandResponse.of(room.getTargetBandId(), bands.get(room.getTargetBandId())),
        BandResponse.of(room.getInquirerBandId(), bands.get(room.getInquirerBandId())),
        chatAccessChecker.findMyBandIds(room, userId),
        chatAccessChecker.canWrite(room, userId),
        chatAccessChecker.canAnswer(room, userId));
  }
}
