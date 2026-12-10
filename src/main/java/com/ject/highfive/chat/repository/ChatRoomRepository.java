package com.ject.highfive.chat.repository;

import com.ject.highfive.chat.entity.ChatRoom;
import jakarta.persistence.LockModeType;
import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

public interface ChatRoomRepository extends JpaRepository<ChatRoom, Long> {

  // 이미 문의한 공고면 열린 방으로 보낸다 (문의 채팅 비고). 닫힌 방(한쪽이 나간 방)은 찾지 않아 새 방을 만든다 (#22)
  Optional<ChatRoom> findByOpenRecruitPostIdAndInquirerBandId(
      Long openRecruitPostId, Long inquirerBandId);

  // 벌크 UPDATE는 @Version을 확인하지도 올리지도 않아, 같은 방에 동시에 보낸 메시지끼리 충돌하지 않는다.
  // 늦게 커밋된 이전 메시지가 더 최근 메시지를 덮어쓰지 않도록 id가 더 클 때만 바꾼다
  @Modifying
  @Query(
      "update ChatRoom r set r.lastMessageId = :messageId, r.lastMessageAt = :createdAt"
          + " where r.id = :roomId and (r.lastMessageId is null or r.lastMessageId < :messageId)")
  int updateLastMessage(
      @Param("roomId") Long roomId,
      @Param("messageId") Long messageId,
      @Param("createdAt") LocalDateTime createdAt);

  // 문의방 나가기 (#22). 이미 나갔으면 처음 나간 시각을 그대로 둔다.
  // 한쪽이라도 나가면 닫힌 방이라, 같은 공고·프로필에 다시 문의할 수 있도록 열린 방 표시를 지운다.
  // 나가기 서비스는 트랜잭션 없이 부르므로 각자 트랜잭션에서 끝낸다.
  // 수락·거절은 비관적 락(findForUpdateById)으로 읽으므로 이 값들을 이전 값으로 덮어쓰지 않는다
  @Transactional
  @Modifying
  @Query(
      "update ChatRoom r set r.targetLeftAt = :now,"
          + " r.openRecruitPostId = null, r.profileTargetBandId = null"
          + " where r.id = :roomId and r.targetLeftAt is null")
  int markTargetLeft(@Param("roomId") Long roomId, @Param("now") LocalDateTime now);

  @Transactional
  @Modifying
  @Query(
      "update ChatRoom r set r.inquirerLeftAt = :now,"
          + " r.openRecruitPostId = null, r.profileTargetBandId = null"
          + " where r.id = :roomId and r.inquirerLeftAt is null")
  int markInquirerLeft(@Param("roomId") Long roomId, @Param("now") LocalDateTime now);

  // 수락·거절이 동시에 오면 차례로 처리한다. 뒤 요청은 앞 요청이 바꾼 상태를 보고 CHAT_003이 된다.
  // findForUpdate…의 ForUpdate는 Spring Data가 무시하는 부분으로, 락 없는 findById와 이름으로 구분한다
  @Lock(LockModeType.PESSIMISTIC_WRITE)
  Optional<ChatRoom> findForUpdateById(Long id);

  // 메시지함. 탭이 고른 방만.
  // - 받은 문의·보낸 문의: 내가 대표자인 밴드가 문의를 받은 밴드·문의한 밴드인 문의방 (팀원은 볼 수 없다, #19).
  //   우리 쪽이 나간 방은 다시 나타나지 않는다 (#22)
  // - 공연 채팅: 내 밴드가 그 공연의 JOINED 참여 팀인 공연 채팅방 (공연에서 빠지면 바로 안 보인다).
  //   내가 나간 뒤 활동(새 메시지)이 있을 때만 다시 보인다
  // 메시지가 없는 방은 만든 시각으로 정렬한다
  // 내가 차단한 방은 보이지 않는다
  @Query(
      value =
          "select r from ChatRoom r"
              + " left join ChatRoomUserState s on s.roomId = r.id and s.userId = :userId"
              + " where (("
              + "r.type = com.ject.highfive.chat.entity.ChatRoomType.INQUIRY"
              + " and ((:received = true and r.targetBandId in :inquiryBandIds"
              + " and r.targetLeftAt is null)"
              + " or (:sent = true and r.inquirerBandId in :inquiryBandIds"
              + " and r.inquirerLeftAt is null)))"
              + " or (:concert = true"
              + " and r.type = com.ject.highfive.chat.entity.ChatRoomType.CONCERT"
              + " and exists (select 1 from ConcertTeam t where t.concert.id = r.concertId"
              + " and t.status = com.ject.highfive.concert.entity.ConcertTeamStatus.JOINED"
              + " and t.bandId in :concertBandIds)))"
              + " and (s.leftAt is null or coalesce(r.lastMessageAt, r.createdAt) > s.leftAt)"
              + " and (s.id is null or s.blocked = false)"
              + " order by coalesce(r.lastMessageAt, r.createdAt) desc, r.id desc",
      countQuery =
          "select count(r) from ChatRoom r"
              + " left join ChatRoomUserState s on s.roomId = r.id and s.userId = :userId"
              + " where (("
              + "r.type = com.ject.highfive.chat.entity.ChatRoomType.INQUIRY"
              + " and ((:received = true and r.targetBandId in :inquiryBandIds"
              + " and r.targetLeftAt is null)"
              + " or (:sent = true and r.inquirerBandId in :inquiryBandIds"
              + " and r.inquirerLeftAt is null)))"
              + " or (:concert = true"
              + " and r.type = com.ject.highfive.chat.entity.ChatRoomType.CONCERT"
              + " and exists (select 1 from ConcertTeam t where t.concert.id = r.concertId"
              + " and t.status = com.ject.highfive.concert.entity.ConcertTeamStatus.JOINED"
              + " and t.bandId in :concertBandIds)))"
              + " and (s.leftAt is null or coalesce(r.lastMessageAt, r.createdAt) > s.leftAt)"
              + " and (s.id is null or s.blocked = false)")
  Page<ChatRoom> findVisibleRooms(
      @Param("userId") Long userId,
      @Param("inquiryBandIds") Collection<Long> inquiryBandIds,
      @Param("concertBandIds") Collection<Long> concertBandIds,
      @Param("received") boolean received,
      @Param("sent") boolean sent,
      @Param("concert") boolean concert,
      Pageable pageable);

  // 이미 같은 밴드 프로필에 문의했으면 열린 방으로 보낸다. 닫힌 방은 profile_target_band_id가 NULL이라 찾지 않는다 (#22)
  Optional<ChatRoom> findByProfileTargetBandIdAndInquirerBandId(
      Long profileTargetBandId, Long inquirerBandId);

  // 공연 채팅방 (공연마다 하나)
  Optional<ChatRoom> findByConcertRoomConcertId(Long concertId);

  // 밴드가 참여한 채팅방 (대표자 변경 안내를 남길 곳). 메시지함·권한과 같은 기준이다
  // - 문의방: 문의를 받은 밴드이거나 문의한 밴드. 그 밴드 쪽이 나간 방은 뺀다 (#22)
  // - 공연 채팅방: 그 공연의 JOINED 참여 팀
  @Query(
      "select r from ChatRoom r"
          + " where (r.type = com.ject.highfive.chat.entity.ChatRoomType.INQUIRY"
          + " and ((r.targetBandId = :bandId and r.targetLeftAt is null)"
          + " or (r.inquirerBandId = :bandId and r.inquirerLeftAt is null)))"
          + " or (r.type = com.ject.highfive.chat.entity.ChatRoomType.CONCERT"
          + " and exists (select 1 from ConcertTeam t where t.concert.id = r.concertId"
          + " and t.status = com.ject.highfive.concert.entity.ConcertTeamStatus.JOINED"
          + " and t.bandId = :bandId))")
  List<ChatRoom> findRoomsOfBand(@Param("bandId") Long bandId);
}
