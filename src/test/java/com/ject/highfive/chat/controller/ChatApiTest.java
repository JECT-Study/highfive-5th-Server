package com.ject.highfive.chat.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.ject.highfive.band.entity.Band;
import com.ject.highfive.band.entity.BandMember;
import com.ject.highfive.band.repository.BandMemberRepository;
import com.ject.highfive.band.repository.BandRepository;
import com.ject.highfive.chat.repository.ChatRoomRepository;
import com.ject.highfive.chat.service.ConcertTeamJoinedEvent;
import com.ject.highfive.chat.service.InquiryCreatedEvent;
import com.ject.highfive.concert.entity.Concert;
import com.ject.highfive.concert.entity.ConcertTeam;
import com.ject.highfive.concert.entity.ConcertTeamStatus;
import com.ject.highfive.concert.entity.Genre;
import com.ject.highfive.concert.repository.ConcertRepository;
import com.ject.highfive.concert.repository.ConcertTeamRepository;
import com.ject.highfive.global.security.jwt.JwtTokenProvider;
import com.ject.highfive.moderation.entity.BannedWord;
import com.ject.highfive.moderation.repository.BannedWordRepository;
import com.ject.highfive.recruit.repository.RecruitPostRepository;
import com.ject.highfive.report.entity.Report;
import com.ject.highfive.report.entity.ReportTargetType;
import com.ject.highfive.report.repository.ReportRepository;
import com.ject.highfive.support.ApiIntegrationTest;
import com.ject.highfive.support.BandFixture;
import com.ject.highfive.support.ChatParticipants;
import com.ject.highfive.support.RecruitPostFixture;
import com.ject.highfive.user.entity.User;
import com.ject.highfive.user.repository.UserRepository;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import org.hamcrest.Matchers;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.event.ApplicationEvents;
import org.springframework.test.context.event.RecordApplicationEvents;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.ResultActions;

// 문의하기·메시지·상세·수락·메시지함·읽음을 실제 DB(H2)까지 거쳐 확인한다.
// 테스트끼리 DB를 공유하므로 테스트마다 실제 회원·밴드(ChatParticipants)와 공연·공고를 새로 만든다
@ApiIntegrationTest
@RecordApplicationEvents
class ChatApiTest {

  // 어느 밴드에도 속하지 않은 사용자. 테스트가 만드는 회원 id와 겹치지 않게 가장 큰 값을 쓴다

  @Autowired MockMvc mockMvc;
  @Autowired JwtTokenProvider jwtTokenProvider;
  @Autowired ConcertRepository concertRepository;
  @Autowired RecruitPostRepository recruitPostRepository;
  @Autowired ConcertTeamRepository concertTeamRepository;
  @Autowired UserRepository userRepository;
  @Autowired BandRepository bandRepository;
  @Autowired BandMemberRepository bandMemberRepository;
  @Autowired Clock clock;
  @Autowired ChatRoomRepository chatRoomRepository;
  @Autowired ApplicationEvents events;
  @Autowired ReportRepository reportRepository;
  @Autowired BannedWordRepository bannedWordRepository;

  private Long hostUser;
  private Long hostBand;
  private Long inquirerUser;
  private Long inquirerBand;
  private Long inquirerMember;
  private Long outsiderUser;
  private Long outsiderBand;

  @BeforeEach
  void setUp() {
    ChatParticipants participants =
        ChatParticipants.create(userRepository, bandRepository, bandMemberRepository);
    hostUser = participants.hostUser();
    hostBand = participants.hostBand();
    inquirerUser = participants.inquirerUser();
    inquirerBand = participants.inquirerBand();
    inquirerMember = participants.inquirerMember();
    outsiderUser = participants.outsiderUser();
    outsiderBand = participants.outsiderBand();
  }

  private static final LocalDate FAR_FUTURE = LocalDate.of(2999, 12, 20);

  private Concert savedConcert(Long hostBandId) {
    return savedConcert(hostBandId, FAR_FUTURE);
  }

  // 실제 공연 생성(ConcertService.create)처럼 주최 밴드를 참여 팀(라인업 1번)으로 함께 저장한다.
  // 공연 채팅방의 참여 밴드를 concert_teams로 계산하므로, 없으면 주최 팀이 방에 들어가지 못한다
  private Concert savedConcert(Long hostBandId, LocalDate performDate) {
    Concert concert =
        concertRepository.save(
            Concert.builder()
                .hostBandId(hostBandId)
                .createdBy(1L)
                .title("겨울 합동공연")
                .recruitTeamCount(3)
                .performDate(performDate)
                .genres(List.of(Genre.ROCK))
                .build());
    concertTeamRepository.save(
        ConcertTeam.builder().concert(concert).bandId(hostBandId).lineupOrder(1).build());
    return concert;
  }

  private Long savedPostId() {
    return savedPostId(hostBand);
  }

  // 공고를 올린 밴드를 고른다. 탭 테스트에서 주최자 밴드가 다른 밴드 공고에 문의할 때 쓴다
  private Long savedPostId(Long postingBandId) {
    Concert concert = savedConcert(postingBandId);
    return recruitPostRepository.save(RecruitPostFixture.recruitPost(concert)).getId();
  }

  private String bearer(Long userId) {
    return "Bearer " + jwtTokenProvider.createAccessToken(userId);
  }

  private static Long longAt(MvcResult result, String path) throws Exception {
    Number value = JsonPath.read(result.getResponse().getContentAsString(), path);
    return value.longValue();
  }

  private ResultActions inquire(Long userId, Long postId, Long bandId) throws Exception {
    return mockMvc.perform(
        post("/api/v1/chat-rooms/inquiries")
            .header(HttpHeaders.AUTHORIZATION, bearer(userId))
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"recruitPostId\": %d, \"bandId\": %d}".formatted(postId, bandId)));
  }

  private Long newRoomId() throws Exception {
    return longAt(
        inquire(inquirerUser, savedPostId(), inquirerBand).andReturn(), "$.data.chatRoomId");
  }

  private ResultActions send(Long userId, Long roomId, String content) throws Exception {
    return mockMvc.perform(
        post("/api/v1/chat-rooms/{roomId}/messages", roomId)
            .header(HttpHeaders.AUTHORIZATION, bearer(userId))
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"content\": \"%s\"}".formatted(content)));
  }

  private Long sentMessageId(Long userId, Long roomId, String content) throws Exception {
    return longAt(send(userId, roomId, content).andReturn(), "$.data.messageId");
  }

  private ResultActions read(Long userId, Long roomId, Long messageId) throws Exception {
    return mockMvc.perform(
        patch("/api/v1/chat-rooms/{roomId}/read", roomId)
            .header(HttpHeaders.AUTHORIZATION, bearer(userId))
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"lastReadMessageId\": %d}".formatted(messageId)));
  }

  @Test
  @DisplayName("처음 문의하면 201로 방을 만들고, 같은 문의는 200으로 기존 방을 돌려준다")
  void inquireCreatesThenReuses() throws Exception {
    Long postId = savedPostId();

    MvcResult first =
        inquire(inquirerUser, postId, inquirerBand)
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.status").value(201))
            .andExpect(jsonPath("$.data.created").value(true))
            .andReturn();
    Long roomId = longAt(first, "$.data.chatRoomId");

    inquire(inquirerUser, postId, inquirerBand)
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.created").value(false))
        .andExpect(jsonPath("$.data.chatRoomId").value(roomId));
    // 새 문의 알림은 방이 처음 생길 때 한 번만
    assertThat(events.stream(InquiryCreatedEvent.class))
        .containsExactly(new InquiryCreatedEvent(roomId, hostBand, inquirerBand, inquirerUser));
  }

  @Test
  @DisplayName("우리 밴드의 공고에는 문의할 수 없다 (400 CHAT_002)")
  void sameBandInquiry() throws Exception {
    inquire(hostUser, savedPostId(), hostBand)
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("CHAT_002"));
  }

  @Test
  @DisplayName("내가 대표자가 아닌 밴드로는 문의할 수 없다 (403)")
  void notLeaderBand() throws Exception {
    // 다른 사람이 대표자인 밴드
    inquire(inquirerUser, savedPostId(), outsiderBand).andExpect(status().isForbidden());
    // 팀원으로 속해 있지만 대표자가 아닌 밴드
    inquire(inquirerMember, savedPostId(), inquirerBand).andExpect(status().isForbidden());
  }

  @Test
  @DisplayName("없는 공고에는 문의할 수 없다 (404 RECRUIT_001)")
  void missingPost() throws Exception {
    inquire(inquirerUser, Long.MAX_VALUE, inquirerBand)
        .andExpect(status().isNotFound())
        .andExpect(jsonPath("$.code").value("RECRUIT_001"));
  }

  @Test
  @DisplayName("양쪽 밴드의 대표자는 메시지를 보내고, 다른 밴드 사용자는 보내지도 보지도 못한다")
  void sendAndAccess() throws Exception {
    Long roomId = newRoomId();

    send(inquirerUser, roomId, "안녕하세요")
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.data.type").value("TEXT"))
        .andExpect(jsonPath("$.data.senderUserId").value(inquirerUser))
        .andExpect(jsonPath("$.data.senderBandId").value(inquirerBand))
        .andExpect(jsonPath("$.data.content").value("안녕하세요"));
    send(hostUser, roomId, "반갑습니다")
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.data.senderBandId").value(hostBand));

    send(outsiderUser, roomId, "끼어들기").andExpect(status().isForbidden());
    mockMvc
        .perform(
            get("/api/v1/chat-rooms/{roomId}/messages", roomId)
                .header(HttpHeaders.AUTHORIZATION, bearer(outsiderUser)))
        .andExpect(status().isForbidden());
  }

  @Test
  @DisplayName("문의방은 대표자끼리의 1대1이라 팀원은 메시지함에도 없고, 방·메시지를 볼 수도 보낼 수도 없다 (#19)")
  void memberCannotSeeInquiryRoom() throws Exception {
    Long roomId = newRoomId();

    listRooms(inquirerMember).andExpect(jsonPath("$.data.totalElements").value(0));
    listRooms(inquirerMember, "SENT").andExpect(jsonPath("$.data.totalElements").value(0));
    mockMvc
        .perform(
            get("/api/v1/chat-rooms/{roomId}", roomId)
                .header(HttpHeaders.AUTHORIZATION, bearer(inquirerMember)))
        .andExpect(status().isForbidden());
    mockMvc
        .perform(
            get("/api/v1/chat-rooms/{roomId}/messages", roomId)
                .header(HttpHeaders.AUTHORIZATION, bearer(inquirerMember)))
        .andExpect(status().isForbidden());
    send(inquirerMember, roomId, "팀원입니다").andExpect(status().isForbidden());
  }

  @Test
  @DisplayName("빈 메시지는 보낼 수 없다 (400)")
  void blankMessage() throws Exception {
    send(inquirerUser, newRoomId(), " ").andExpect(status().isBadRequest());
  }

  @Test
  @DisplayName("메시지 목록은 최신순이고, nextCursor로 이전 메시지를 더 불러온다")
  void listWithCursor() throws Exception {
    Long roomId = newRoomId();
    send(inquirerUser, roomId, "하나");
    send(hostUser, roomId, "둘");
    send(inquirerUser, roomId, "셋");

    MvcResult firstPage =
        mockMvc
            .perform(
                get("/api/v1/chat-rooms/{roomId}/messages", roomId)
                    .param("size", "2")
                    .header(HttpHeaders.AUTHORIZATION, bearer(inquirerUser)))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.messages.length()").value(2))
            .andExpect(jsonPath("$.data.messages[0].content").value("셋"))
            .andExpect(jsonPath("$.data.messages[1].content").value("둘"))
            .andExpect(jsonPath("$.data.hasNext").value(true))
            .andReturn();
    Long cursor = longAt(firstPage, "$.data.nextCursor");

    mockMvc
        .perform(
            get("/api/v1/chat-rooms/{roomId}/messages", roomId)
                .param("size", "2")
                .param("before", String.valueOf(cursor))
                .header(HttpHeaders.AUTHORIZATION, bearer(hostUser)))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.messages.length()").value(1))
        .andExpect(jsonPath("$.data.messages[0].content").value("하나"))
        .andExpect(jsonPath("$.data.hasNext").value(false))
        .andExpect(jsonPath("$.data.nextCursor").doesNotExist());
  }

  @Test
  @DisplayName("방 상세: 공고 밴드 대표자에게만 수락 버튼이 보이고, 양쪽 대표자 모두 입력할 수 있다")
  void detail() throws Exception {
    Long roomId = newRoomId();

    mockMvc
        .perform(
            get("/api/v1/chat-rooms/{roomId}", roomId)
                .header(HttpHeaders.AUTHORIZATION, bearer(hostUser)))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.inquiryStatus").value("PENDING"))
        .andExpect(jsonPath("$.data.targetBand.bandId").value(hostBand))
        .andExpect(jsonPath("$.data.targetBand.name").isNotEmpty())
        .andExpect(jsonPath("$.data.inquirerBand.bandId").value(inquirerBand))
        .andExpect(jsonPath("$.data.inquirerBand.name").isNotEmpty())
        .andExpect(jsonPath("$.data.concertTitle").value("겨울 합동공연"))
        .andExpect(jsonPath("$.data.myBandIds[0]").value(hostBand))
        .andExpect(jsonPath("$.data.canWrite").value(true))
        .andExpect(jsonPath("$.data.canAnswer").value(true))
        .andExpect(jsonPath("$.data.myLastReadMessageId").doesNotExist());

    mockMvc
        .perform(
            get("/api/v1/chat-rooms/{roomId}", roomId)
                .header(HttpHeaders.AUTHORIZATION, bearer(inquirerUser)))
        .andExpect(jsonPath("$.data.canWrite").value(true))
        .andExpect(jsonPath("$.data.canAnswer").value(false));
  }

  @Test
  @DisplayName("없는 방은 404 CHAT_001")
  void missingRoom() throws Exception {
    mockMvc
        .perform(
            get("/api/v1/chat-rooms/{roomId}", Long.MAX_VALUE)
                .header(HttpHeaders.AUTHORIZATION, bearer(inquirerUser)))
        .andExpect(status().isNotFound())
        .andExpect(jsonPath("$.code").value("CHAT_001"));
  }

  @Test
  @DisplayName("수락하면 문의한 밴드가 참여 팀이 되고, 수락 시스템 메시지가 남는다")
  void accept() throws Exception {
    Inquiry inquiry = newInquiry();

    answer(hostUser, inquiry.roomId(), "accept")
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.type").value("SYSTEM"))
        .andExpect(jsonPath("$.data.systemType").value("ACCEPTED"))
        .andExpect(jsonPath("$.data.senderUserId").doesNotExist());

    ConcertTeam team =
        concertTeamRepository
            .findByConcertIdAndBandId(inquiry.concertId(), inquirerBand)
            .orElseThrow();
    assertThat(team.getStatus()).isEqualTo(ConcertTeamStatus.JOINED);
    assertThat(team.getLineupOrder()).isNull();
    assertThat(events.stream(ConcertTeamJoinedEvent.class))
        .containsExactly(new ConcertTeamJoinedEvent(inquiry.concertId(), inquirerBand, hostUser));

    mockMvc
        .perform(
            get("/api/v1/chat-rooms/{roomId}", inquiry.roomId())
                .header(HttpHeaders.AUTHORIZATION, bearer(hostUser)))
        .andExpect(jsonPath("$.data.inquiryStatus").value("ACCEPTED"))
        .andExpect(jsonPath("$.data.canAnswer").value(false));
    mockMvc
        .perform(
            get("/api/v1/chat-rooms/{roomId}/messages", inquiry.roomId())
                .header(HttpHeaders.AUTHORIZATION, bearer(inquirerUser)))
        .andExpect(jsonPath("$.data.messages[0].systemType").value("ACCEPTED"));
  }

  @Test
  @DisplayName("거절하면 거절 시스템 메시지만 남고 참여 팀은 생기지 않는다")
  void reject() throws Exception {
    Inquiry inquiry = newInquiry();

    answer(hostUser, inquiry.roomId(), "reject")
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.systemType").value("REJECTED"));

    assertThat(concertTeamRepository.findByConcertIdAndBandId(inquiry.concertId(), inquirerBand))
        .isEmpty();
  }

  @Test
  @DisplayName("이미 답한 문의는 다시 수락·거절할 수 없다 (409 CHAT_003)")
  void alreadyAnswered() throws Exception {
    Long roomId = newInquiry().roomId();
    answer(hostUser, roomId, "accept").andExpect(status().isOk());

    answer(hostUser, roomId, "accept")
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.code").value("CHAT_003"));
    answer(hostUser, roomId, "reject")
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.code").value("CHAT_003"));
  }

  @Test
  @DisplayName("공고 밴드의 대표자가 아니면 수락·거절할 수 없다 (403)")
  void onlyTargetLeaderAnswers() throws Exception {
    Long roomId = newInquiry().roomId();

    answer(inquirerUser, roomId, "accept").andExpect(status().isForbidden());
    answer(outsiderUser, roomId, "reject").andExpect(status().isForbidden());
  }

  @Test
  @DisplayName("끝난 공연의 문의는 수락할 수 없고, 참여 팀도 공연 채팅방도 생기지 않는다")
  void acceptEndedConcertRejected() throws Exception {
    Inquiry inquiry = newInquiry(LocalDate.now(clock).minusDays(1));

    answer(hostUser, inquiry.roomId(), "accept")
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.code").value("CONCERT_017"));

    assertThat(concertTeamRepository.findByConcertIdAndBandId(inquiry.concertId(), inquirerBand))
        .isEmpty();
    assertThat(chatRoomRepository.findByConcertRoomConcertId(inquiry.concertId())).isEmpty();
    // 방은 수락 대기 그대로라 거절은 할 수 있다
    answer(hostUser, inquiry.roomId(), "reject").andExpect(status().isOk());
  }

  @Test
  @DisplayName("예전에 나간 밴드를 수락하면 같은 참여 팀 행으로 다시 합류한다")
  void acceptRejoins() throws Exception {
    Inquiry inquiry = newInquiry();
    Concert concert = concertRepository.findById(inquiry.concertId()).orElseThrow();
    ConcertTeam left =
        concertTeamRepository.save(
            ConcertTeam.builder().concert(concert).bandId(inquirerBand).build());
    left.leave();
    concertTeamRepository.save(left);

    answer(hostUser, inquiry.roomId(), "accept").andExpect(status().isOk());

    ConcertTeam rejoined =
        concertTeamRepository
            .findByConcertIdAndBandId(inquiry.concertId(), inquirerBand)
            .orElseThrow();
    assertThat(rejoined.getId()).isEqualTo(left.getId());
    assertThat(rejoined.getStatus()).isEqualTo(ConcertTeamStatus.JOINED);
  }

  @Test
  @DisplayName("메시지함: 공고 밴드에는 받은 문의, 문의 밴드에는 보낸 문의로 상대 밴드와 함께 보인다")
  void listDirection() throws Exception {
    Long roomId = newRoomId();

    listRooms(hostUser)
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.content[0].chatRoomId").value(roomId))
        .andExpect(jsonPath("$.data.content[0].direction").value("RECEIVED"))
        .andExpect(jsonPath("$.data.content[0].counterpartBand.bandId").value(inquirerBand))
        .andExpect(jsonPath("$.data.content[0].counterpartBand.name").isNotEmpty())
        .andExpect(jsonPath("$.data.content[0].inquiryStatus").value("PENDING"))
        .andExpect(jsonPath("$.data.content[0].concertTitle").value("겨울 합동공연"))
        .andExpect(jsonPath("$.data.content[0].lastMessage").doesNotExist())
        .andExpect(jsonPath("$.data.content[0].unreadCount").value(0));

    listRooms(inquirerUser)
        .andExpect(jsonPath("$.data.content[0].chatRoomId").value(roomId))
        .andExpect(jsonPath("$.data.content[0].direction").value("SENT"))
        .andExpect(jsonPath("$.data.content[0].counterpartBand.bandId").value(hostBand));
  }

  @Test
  @DisplayName("메시지함은 최근 활동순이고, 마지막 메시지를 함께 보여 준다")
  void listOrderByLastActivity() throws Exception {
    Long older = newRoomId();
    Long newer = newRoomId();
    send(hostUser, older, "먼저 만든 방에 답장");

    listRooms(inquirerUser)
        .andExpect(jsonPath("$.data.content[0].chatRoomId").value(older))
        .andExpect(jsonPath("$.data.content[0].lastMessage.type").value("TEXT"))
        .andExpect(jsonPath("$.data.content[0].lastMessage.content").value("먼저 만든 방에 답장"))
        .andExpect(jsonPath("$.data.content[1].chatRoomId").value(newer));
  }

  @Test
  @DisplayName("밴드가 없는 사용자의 메시지함은 비어 있다")
  void listEmptyWithoutBand() throws Exception {
    listRooms(userRepository.save(User.signUp()).getId())
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.content").isEmpty())
        .andExpect(jsonPath("$.data.page").value(1))
        .andExpect(jsonPath("$.data.totalElements").value(0));
  }

  @Test
  @DisplayName("안 읽은 수는 상대 메시지만 세고, 읽음 처리하면 줄어든다")
  void unreadCountAndRead() throws Exception {
    Long roomId = newRoomId();
    sentMessageId(hostUser, roomId, "하나");
    final Long hostLast = sentMessageId(hostUser, roomId, "둘");
    sentMessageId(inquirerUser, roomId, "내가 보낸 메시지");

    listRooms(inquirerUser).andExpect(jsonPath("$.data.content[0].unreadCount").value(2));
    listRooms(hostUser).andExpect(jsonPath("$.data.content[0].unreadCount").value(1));

    read(inquirerUser, roomId, hostLast).andExpect(status().isOk());

    listRooms(inquirerUser).andExpect(jsonPath("$.data.content[0].unreadCount").value(0));
    mockMvc
        .perform(
            get("/api/v1/chat-rooms/{roomId}", roomId)
                .header(HttpHeaders.AUTHORIZATION, bearer(inquirerUser)))
        .andExpect(jsonPath("$.data.myLastReadMessageId").value(hostLast));
  }

  @Test
  @DisplayName("읽음 위치는 앞으로만 움직인다")
  void readForwardOnly() throws Exception {
    Long roomId = newRoomId();
    Long first = sentMessageId(hostUser, roomId, "하나");
    Long second = sentMessageId(hostUser, roomId, "둘");

    read(inquirerUser, roomId, second).andExpect(status().isOk());
    read(inquirerUser, roomId, first).andExpect(status().isOk());

    listRooms(inquirerUser).andExpect(jsonPath("$.data.content[0].unreadCount").value(0));
    mockMvc
        .perform(
            get("/api/v1/chat-rooms/{roomId}", roomId)
                .header(HttpHeaders.AUTHORIZATION, bearer(inquirerUser)))
        .andExpect(jsonPath("$.data.myLastReadMessageId").value(second));
  }

  @Test
  @DisplayName("시스템 메시지(수락)도 안 읽은 수에 들어간다")
  void systemMessageCountsAsUnread() throws Exception {
    Long roomId = newInquiry().roomId();

    answer(hostUser, roomId, "accept").andExpect(status().isOk());

    listRooms(inquirerUser, "SENT").andExpect(jsonPath("$.data.content[0].unreadCount").value(1));
  }

  @Test
  @DisplayName("읽음은 사람마다 따로다. 공연 채팅방에서 대표자가 읽어도 팀원의 안 읽은 수는 그대로다")
  void readIsPerUser() throws Exception {
    Long roomId = newConcertRoomId(FAR_FUTURE);
    Long hostMessage = sentMessageId(hostUser, roomId, "안녕하세요");

    read(inquirerUser, roomId, hostMessage).andExpect(status().isOk());

    listRooms(inquirerUser, "CONCERT")
        .andExpect(jsonPath("$.data.content[0].unreadCount").value(0));
    listRooms(inquirerMember, "CONCERT")
        .andExpect(jsonPath("$.data.content[0].unreadCount").value(1));
  }

  @Test
  @DisplayName("다른 방의 메시지로는 읽음 처리할 수 없고(400 CHAT_007), 방의 멤버가 아니면 403")
  void readRejected() throws Exception {
    Long roomId = newRoomId();
    Long otherRoomId = newRoomId();
    Long otherMessage = sentMessageId(hostUser, otherRoomId, "다른 방");

    read(inquirerUser, roomId, otherMessage)
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("CHAT_007"));
    read(outsiderUser, otherRoomId, otherMessage).andExpect(status().isForbidden());
  }

  @Test
  @DisplayName("메시지함 탭: 받은 문의는 우리 공고에 온 문의만, 보낸 문의는 우리가 한 문의만, 전체는 둘 다")
  void listByTab() throws Exception {
    // 우리(주최자 밴드) 공고에 문의 밴드가 문의 → 주최자에게 받은 문의
    Long received = newRoomId();
    // 우리(주최자 밴드)가 외부 밴드 공고에 문의 → 주최자에게 보낸 문의
    Long sent =
        longAt(
            inquire(hostUser, savedPostId(outsiderBand), hostBand).andReturn(),
            "$.data.chatRoomId");

    listRooms(hostUser, "ALL")
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.totalElements").value(2));
    listRooms(hostUser, "RECEIVED")
        .andExpect(jsonPath("$.data.totalElements").value(1))
        .andExpect(jsonPath("$.data.content[0].chatRoomId").value(received))
        .andExpect(jsonPath("$.data.content[0].direction").value("RECEIVED"));
    listRooms(hostUser, "SENT")
        .andExpect(jsonPath("$.data.totalElements").value(1))
        .andExpect(jsonPath("$.data.content[0].chatRoomId").value(sent))
        .andExpect(jsonPath("$.data.content[0].direction").value("SENT"));
  }

  @Test
  @DisplayName("탭을 보내지 않으면 전체, 목록에 없는 탭이면 400 COMMON_004")
  void listTabDefaultAndInvalid() throws Exception {
    newRoomId();

    listRooms(inquirerUser).andExpect(jsonPath("$.data.totalElements").value(1));
    listRooms(inquirerUser, "UNKNOWN")
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("COMMON_004"));
  }

  @Test
  @DisplayName("문의방을 나가면 나간 쪽 메시지함에서 사라지고, 방도 열 수 없다 (#22)")
  void leaveHidesInquiryRoom() throws Exception {
    Long roomId = newRoomId();
    sentMessageId(hostUser, roomId, "나가기 전 메시지");

    leave(inquirerUser, roomId).andExpect(status().isOk());

    listRooms(inquirerUser).andExpect(jsonPath("$.data.totalElements").value(0));
    listRooms(inquirerUser, "SENT").andExpect(jsonPath("$.data.totalElements").value(0));
    mockMvc
        .perform(
            get("/api/v1/chat-rooms/{roomId}", roomId)
                .header(HttpHeaders.AUTHORIZATION, bearer(inquirerUser)))
        .andExpect(status().isForbidden());
    mockMvc
        .perform(
            get("/api/v1/chat-rooms/{roomId}/messages", roomId)
                .header(HttpHeaders.AUTHORIZATION, bearer(inquirerUser)))
        .andExpect(status().isForbidden());
  }

  @Test
  @DisplayName("문의방을 나간 뒤 대표자를 위임해도 새 대표자에게 방이 나타나지 않고, 대표자 변경 안내도 남지 않는다")
  void leftRoomStaysHiddenAfterDelegation() throws Exception {
    Long roomId = newRoomId();
    leave(inquirerUser, roomId).andExpect(status().isOk());

    delegateLeader(inquirerUser, inquirerBand, inquirerMember).andExpect(status().isOk());

    listRooms(inquirerMember).andExpect(jsonPath("$.data.totalElements").value(0));
    mockMvc
        .perform(
            get("/api/v1/chat-rooms/{roomId}", roomId)
                .header(HttpHeaders.AUTHORIZATION, bearer(inquirerMember)))
        .andExpect(status().isForbidden());
    mockMvc
        .perform(
            get("/api/v1/chat-rooms/{roomId}/messages", roomId)
                .header(HttpHeaders.AUTHORIZATION, bearer(hostUser)))
        .andExpect(jsonPath("$.data.messages").isEmpty());
  }

  @Test
  @DisplayName("문의방을 나가도 상대에게는 그대로 보이고, 상대는 방을 열 수 있다")
  void leaveKeepsRoomForCounterpart() throws Exception {
    Long roomId = newRoomId();

    leave(inquirerUser, roomId).andExpect(status().isOk());

    listRooms(hostUser)
        .andExpect(jsonPath("$.data.totalElements").value(1))
        .andExpect(jsonPath("$.data.content[0].chatRoomId").value(roomId));
    mockMvc
        .perform(
            get("/api/v1/chat-rooms/{roomId}", roomId)
                .header(HttpHeaders.AUTHORIZATION, bearer(hostUser)))
        .andExpect(status().isOk());
  }

  @Test
  @DisplayName("상대가 나가면 방 상세에 counterpartLeft가 오고 입력·수락 버튼이 사라진다. 보내기·수락은 409 CHAT_014 (#22)")
  void counterpartLeft() throws Exception {
    Long roomId = newRoomId();
    mockMvc
        .perform(
            get("/api/v1/chat-rooms/{roomId}", roomId)
                .header(HttpHeaders.AUTHORIZATION, bearer(hostUser)))
        .andExpect(jsonPath("$.data.counterpartLeft").value(false));

    leave(inquirerUser, roomId).andExpect(status().isOk());

    mockMvc
        .perform(
            get("/api/v1/chat-rooms/{roomId}", roomId)
                .header(HttpHeaders.AUTHORIZATION, bearer(hostUser)))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.counterpartLeft").value(true))
        .andExpect(jsonPath("$.data.canWrite").value(false))
        .andExpect(jsonPath("$.data.canAnswer").value(false));
    send(hostUser, roomId, "아직 계세요?")
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.code").value("CHAT_014"));
    answer(hostUser, roomId, "accept")
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.code").value("CHAT_014"));
  }

  @Test
  @DisplayName("문의를 받은 쪽이 나가면 그 쪽은 수락·거절할 수 없고(403), 문의한 쪽에는 counterpartLeft가 온다")
  void leftTargetCannotAnswer() throws Exception {
    Long roomId = newRoomId();

    leave(hostUser, roomId).andExpect(status().isOk());

    answer(hostUser, roomId, "accept").andExpect(status().isForbidden());
    answer(hostUser, roomId, "reject").andExpect(status().isForbidden());
    mockMvc
        .perform(
            get("/api/v1/chat-rooms/{roomId}", roomId)
                .header(HttpHeaders.AUTHORIZATION, bearer(inquirerUser)))
        .andExpect(jsonPath("$.data.counterpartLeft").value(true))
        .andExpect(jsonPath("$.data.canWrite").value(false));
  }

  @Test
  @DisplayName("방의 멤버가 아니면 나갈 수 없고(403), 없는 방은 404")
  void leaveRejected() throws Exception {
    Long roomId = newRoomId();

    leave(outsiderUser, roomId).andExpect(status().isForbidden());
    leave(inquirerUser, Long.MAX_VALUE)
        .andExpect(status().isNotFound())
        .andExpect(jsonPath("$.code").value("CHAT_001"));
  }

  @Test
  @DisplayName("밴드 프로필 문의: 처음이면 201로 방을 만들고, 같은 문의는 200으로 기존 방을 돌려준다")
  void bandInquiryCreatesThenReuses() throws Exception {
    MvcResult first =
        bandInquire(inquirerUser, hostBand, inquirerBand)
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.data.created").value(true))
            .andReturn();
    Long roomId = longAt(first, "$.data.chatRoomId");

    bandInquire(inquirerUser, hostBand, inquirerBand)
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.created").value(false))
        .andExpect(jsonPath("$.data.chatRoomId").value(roomId));
    assertThat(events.stream(InquiryCreatedEvent.class))
        .containsExactly(new InquiryCreatedEvent(roomId, hostBand, inquirerBand, inquirerUser));
  }

  @Test
  @DisplayName("밴드 프로필 문의방에는 공고·수락 상태가 없고, 양쪽 대표자 모두 입력할 수 있지만 수락 버튼은 없다")
  void bandInquiryDetail() throws Exception {
    Long roomId = newBandInquiryRoomId();

    mockMvc
        .perform(
            get("/api/v1/chat-rooms/{roomId}", roomId)
                .header(HttpHeaders.AUTHORIZATION, bearer(hostUser)))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.recruitPostId").doesNotExist())
        .andExpect(jsonPath("$.data.concertId").doesNotExist())
        .andExpect(jsonPath("$.data.concertTitle").doesNotExist())
        .andExpect(jsonPath("$.data.inquiryStatus").doesNotExist())
        .andExpect(jsonPath("$.data.targetBand.bandId").value(hostBand))
        .andExpect(jsonPath("$.data.inquirerBand.bandId").value(inquirerBand))
        .andExpect(jsonPath("$.data.canWrite").value(true))
        .andExpect(jsonPath("$.data.canAnswer").value(false));

    send(hostUser, roomId, "프로필 보고 연락 주셨군요").andExpect(status().isCreated());
    send(inquirerUser, roomId, "네 반갑습니다").andExpect(status().isCreated());
  }

  @Test
  @DisplayName("밴드 프로필 문의는 수락·거절할 수 없다 (400 CHAT_008)")
  void bandInquiryNotAnswerable() throws Exception {
    Long roomId = newBandInquiryRoomId();

    answer(hostUser, roomId, "accept")
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("CHAT_008"));
    answer(hostUser, roomId, "reject")
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("CHAT_008"));
  }

  @Test
  @DisplayName("밴드 프로필 문의: 우리 밴드면 400, 대표자가 아니면 403, 없는 밴드면 404 BAND_004")
  void bandInquiryRejected() throws Exception {
    bandInquire(hostUser, hostBand, hostBand)
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("CHAT_002"));
    bandInquire(inquirerMember, hostBand, inquirerBand).andExpect(status().isForbidden());
    bandInquire(inquirerUser, Long.MAX_VALUE, inquirerBand)
        .andExpect(status().isNotFound())
        .andExpect(jsonPath("$.code").value("BAND_004"));
  }

  @Test
  @DisplayName("밴드 프로필 문의는 방향마다 따로이고, 메시지함에 받은 문의·보낸 문의로 나뉜다")
  void bandInquiryDirection() throws Exception {
    Long toHost = newBandInquiryRoomId();
    Long toInquirer =
        longAt(bandInquire(hostUser, inquirerBand, hostBand).andReturn(), "$.data.chatRoomId");

    assertThat(toHost).isNotEqualTo(toInquirer);
    listRooms(hostUser, "RECEIVED")
        .andExpect(jsonPath("$.data.totalElements").value(1))
        .andExpect(jsonPath("$.data.content[0].chatRoomId").value(toHost));
    listRooms(hostUser, "SENT")
        .andExpect(jsonPath("$.data.totalElements").value(1))
        .andExpect(jsonPath("$.data.content[0].chatRoomId").value(toInquirer));
  }

  @Test
  @DisplayName("같은 두 밴드라도 공고 문의방과 밴드 프로필 문의방은 따로다")
  void bandInquirySeparateFromPostInquiry() throws Exception {
    Long postRoom = newRoomId();
    Long profileRoom = newBandInquiryRoomId();

    assertThat(postRoom).isNotEqualTo(profileRoom);
    listRooms(inquirerUser).andExpect(jsonPath("$.data.totalElements").value(2));
  }

  @Test
  @DisplayName("공연 채팅방: 합류한 팀이 없으면 아직 없고(404), 첫 수락 때 생겨 참여 팀 멤버가 볼 수 있다")
  void concertRoomCreatedOnFirstAccept() throws Exception {
    Inquiry inquiry = newInquiry();
    concertRoom(hostUser, inquiry.concertId())
        .andExpect(status().isNotFound())
        .andExpect(jsonPath("$.code").value("CHAT_001"));

    answer(hostUser, inquiry.roomId(), "accept").andExpect(status().isOk());

    concertRoom(hostUser, inquiry.concertId())
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.type").value("CONCERT"))
        .andExpect(jsonPath("$.data.concertId").value(inquiry.concertId()))
        .andExpect(jsonPath("$.data.concertTitle").value("겨울 합동공연"))
        .andExpect(jsonPath("$.data.targetBand").doesNotExist())
        .andExpect(jsonPath("$.data.inquirerBand").doesNotExist())
        .andExpect(jsonPath("$.data.participantBands.length()").value(2))
        .andExpect(jsonPath("$.data.canWrite").value(true))
        .andExpect(jsonPath("$.data.canAnswer").value(false));
    concertRoom(inquirerUser, inquiry.concertId())
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.myBandIds[0]").value(inquirerBand))
        .andExpect(jsonPath("$.data.canWrite").value(true));
    concertRoom(inquirerMember, inquiry.concertId())
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.canWrite").value(false));
    concertRoom(outsiderUser, inquiry.concertId()).andExpect(status().isForbidden());
  }

  @Test
  @DisplayName("공연 채팅방은 공연마다 하나다. 두 번째 팀이 합류해도 같은 방에 참여 밴드만 늘어난다")
  void concertRoomSharedByAllTeams() throws Exception {
    Concert concert = savedConcert(hostBand);
    Long postId = recruitPostRepository.save(RecruitPostFixture.recruitPost(concert)).getId();
    Long first =
        longAt(inquire(inquirerUser, postId, inquirerBand).andReturn(), "$.data.chatRoomId");
    Long second =
        longAt(inquire(outsiderUser, postId, outsiderBand).andReturn(), "$.data.chatRoomId");

    answer(hostUser, first, "accept").andExpect(status().isOk());
    Long roomId = longAt(concertRoom(hostUser, concert.getId()).andReturn(), "$.data.chatRoomId");
    answer(hostUser, second, "accept").andExpect(status().isOk());

    concertRoom(outsiderUser, concert.getId())
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.chatRoomId").value(roomId))
        .andExpect(jsonPath("$.data.participantBands.length()").value(3));
  }

  @Test
  @DisplayName("공연 채팅방: 참여 팀 대표자는 보내고, 팀원은 못 보내며, 공연에서 빠진 팀은 바로 못 본다")
  void concertRoomMessagesAndLeavingConcert() throws Exception {
    Inquiry inquiry = newInquiry();
    answer(hostUser, inquiry.roomId(), "accept").andExpect(status().isOk());
    Long roomId =
        longAt(concertRoom(hostUser, inquiry.concertId()).andReturn(), "$.data.chatRoomId");

    send(hostUser, roomId, "합동공연 잘 부탁드려요")
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.data.senderBandId").value(hostBand));
    send(inquirerUser, roomId, "저희도요").andExpect(status().isCreated());
    send(inquirerMember, roomId, "팀원입니다").andExpect(status().isForbidden());

    // 문의 밴드가 공연에서 빠짐
    ConcertTeam team =
        concertTeamRepository
            .findByConcertIdAndBandId(inquiry.concertId(), inquirerBand)
            .orElseThrow();
    team.leave();
    concertTeamRepository.save(team);

    concertRoom(inquirerUser, inquiry.concertId()).andExpect(status().isForbidden());
    send(inquirerUser, roomId, "아직 있나요").andExpect(status().isForbidden());
  }

  @Test
  @DisplayName("공연 채팅방의 참여 밴드에 삭제된 밴드는 나오지 않고, 남은 팀은 계속 대화할 수 있다")
  void concertRoomHidesDeletedBand() throws Exception {
    Inquiry inquiry = newInquiry();
    answer(hostUser, inquiry.roomId(), "accept").andExpect(status().isOk());
    Long roomId =
        longAt(concertRoom(hostUser, inquiry.concertId()).andReturn(), "$.data.chatRoomId");

    // 혼자인 밴드의 대표자가 탈퇴하면 밴드만 삭제되고 참여 팀 행은 JOINED로 남는다
    Band deleted = bandRepository.findById(inquirerBand).orElseThrow();
    deleted.delete(LocalDateTime.now(clock));
    bandRepository.save(deleted);

    concertRoom(hostUser, inquiry.concertId())
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.participantBands.length()").value(1))
        .andExpect(jsonPath("$.data.participantBands[0].bandId").value(hostBand));
    send(hostUser, roomId, "남은 팀끼리 이야기해요").andExpect(status().isCreated());
  }

  @Test
  @DisplayName("공연 채팅방은 수락·거절할 수 없다 (400 CHAT_008)")
  void concertRoomNotAnswerable() throws Exception {
    Inquiry inquiry = newInquiry();
    answer(hostUser, inquiry.roomId(), "accept").andExpect(status().isOk());
    Long roomId =
        longAt(concertRoom(hostUser, inquiry.concertId()).andReturn(), "$.data.chatRoomId");

    answer(hostUser, roomId, "accept")
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("CHAT_008"));
  }

  @Test
  @DisplayName("메시지함 공연 채팅 탭: 참여 팀 멤버에게 공연 채팅방이 보이고, 전체에는 문의방과 함께 나온다")
  void listConcertTab() throws Exception {
    Inquiry inquiry = newInquiry();
    answer(hostUser, inquiry.roomId(), "accept").andExpect(status().isOk());
    Long concertRoomId =
        longAt(concertRoom(hostUser, inquiry.concertId()).andReturn(), "$.data.chatRoomId");

    listRooms(hostUser, "CONCERT")
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.totalElements").value(1))
        .andExpect(jsonPath("$.data.content[0].chatRoomId").value(concertRoomId))
        .andExpect(jsonPath("$.data.content[0].type").value("CONCERT"))
        .andExpect(jsonPath("$.data.content[0].direction").doesNotExist())
        .andExpect(jsonPath("$.data.content[0].counterpartBand").doesNotExist())
        .andExpect(jsonPath("$.data.content[0].concertTitle").value("겨울 합동공연"));
    listRooms(hostUser, "ALL").andExpect(jsonPath("$.data.totalElements").value(2));
    listRooms(hostUser, "RECEIVED")
        .andExpect(jsonPath("$.data.totalElements").value(1))
        .andExpect(jsonPath("$.data.content[0].chatRoomId").value(inquiry.roomId()));
    // 문의 밴드의 팀원도 공연 채팅방을 본다 (보기만 가능)
    listRooms(inquirerMember, "CONCERT").andExpect(jsonPath("$.data.totalElements").value(1));

    // 전체 탭에도 공연 채팅방만 있다. 문의방은 대표자끼리라 팀원에게 보이지 않는다
    listRooms(inquirerMember, "ALL").andExpect(jsonPath("$.data.totalElements").value(1));

    // 참여 팀이 아닌 밴드에는 보이지 않는다
    listRooms(outsiderUser, "CONCERT").andExpect(jsonPath("$.data.totalElements").value(0));
  }

  @Test
  @DisplayName("공연 채팅방도 안 읽은 수가 나오고, 공연에서 빠진 팀의 메시지함에서는 바로 사라진다")
  void listConcertRoomUnreadAndLeavingConcert() throws Exception {
    Inquiry inquiry = newInquiry();
    answer(hostUser, inquiry.roomId(), "accept").andExpect(status().isOk());
    Long concertRoomId =
        longAt(concertRoom(hostUser, inquiry.concertId()).andReturn(), "$.data.chatRoomId");
    send(hostUser, concertRoomId, "리허설 일정 공유드려요").andExpect(status().isCreated());

    listRooms(inquirerUser, "CONCERT")
        .andExpect(jsonPath("$.data.content[0].unreadCount").value(1))
        .andExpect(jsonPath("$.data.content[0].lastMessage.content").value("리허설 일정 공유드려요"));

    ConcertTeam team =
        concertTeamRepository
            .findByConcertIdAndBandId(inquiry.concertId(), inquirerBand)
            .orElseThrow();
    team.leave();
    concertTeamRepository.save(team);

    listRooms(inquirerUser, "CONCERT").andExpect(jsonPath("$.data.totalElements").value(0));
  }

  @Test
  @DisplayName("공연 채팅방은 공연 전에는 나갈 수 없다 (400 CHAT_009, canLeave false)")
  void concertRoomNotLeavableBeforeConcert() throws Exception {
    Long roomId = newConcertRoomId(FAR_FUTURE);

    leave(inquirerUser, roomId)
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("CHAT_009"));
    mockMvc
        .perform(
            get("/api/v1/chat-rooms/{roomId}", roomId)
                .header(HttpHeaders.AUTHORIZATION, bearer(inquirerUser)))
        .andExpect(jsonPath("$.data.canLeave").value(false));
    listRooms(inquirerUser, "CONCERT")
        .andExpect(jsonPath("$.data.totalElements").value(1))
        .andExpect(jsonPath("$.data.content[0].canLeave").value(false));
  }

  @Test
  @DisplayName("공연 당일에는 아직 나갈 수 없다 (23:59까지 공연일)")
  void concertRoomNotLeavableOnConcertDay() throws Exception {
    Long roomId = newConcertRoomId(LocalDate.now(clock));

    leave(inquirerUser, roomId)
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("CHAT_009"));
  }

  @Test
  @DisplayName("공연일이 지나면 공연 채팅방을 나갈 수 있고, 나간 뒤 새 메시지가 와도 다시 나타나지 않는다 (#22)")
  void concertRoomLeavableAfterConcert() throws Exception {
    Long roomId = newConcertRoomId(LocalDate.now(clock).minusDays(1));

    mockMvc
        .perform(
            get("/api/v1/chat-rooms/{roomId}", roomId)
                .header(HttpHeaders.AUTHORIZATION, bearer(inquirerUser)))
        .andExpect(jsonPath("$.data.canLeave").value(true));
    listRooms(inquirerUser, "CONCERT")
        .andExpect(jsonPath("$.data.content[0].canLeave").value(true));

    leave(inquirerUser, roomId).andExpect(status().isOk());

    listRooms(inquirerUser, "CONCERT").andExpect(jsonPath("$.data.totalElements").value(0));
    send(hostUser, roomId, "나간 뒤 공지").andExpect(status().isCreated());
    listRooms(inquirerUser, "CONCERT").andExpect(jsonPath("$.data.totalElements").value(0));
    mockMvc
        .perform(
            get("/api/v1/chat-rooms/{roomId}", roomId)
                .header(HttpHeaders.AUTHORIZATION, bearer(inquirerUser)))
        .andExpect(status().isForbidden());
    // 나가기는 사람마다라 같은 팀의 팀원에게는 그대로 보인다
    listRooms(inquirerMember, "CONCERT").andExpect(jsonPath("$.data.totalElements").value(1));
  }

  @Test
  @DisplayName("공연일이 미정인 공연 채팅방은 나갈 수 없다")
  void concertRoomNotLeavableWithoutPerformDate() throws Exception {
    Long roomId = newConcertRoomId(null);

    leave(inquirerUser, roomId)
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("CHAT_009"));
  }

  @Test
  @DisplayName("문의방은 언제든 나갈 수 있다 (canLeave true)")
  void inquiryRoomAlwaysLeavable() throws Exception {
    Long roomId = newRoomId();

    mockMvc
        .perform(
            get("/api/v1/chat-rooms/{roomId}", roomId)
                .header(HttpHeaders.AUTHORIZATION, bearer(inquirerUser)))
        .andExpect(jsonPath("$.data.canLeave").value(true));
    listRooms(inquirerUser).andExpect(jsonPath("$.data.content[0].canLeave").value(true));
  }

  @Test
  @DisplayName("대표자를 위임하면 문의방에 안내가 남고 방이 새 대표자에게 넘어간다. 이전 대표자는 더 볼 수 없다 (#20)")
  void leaderDelegatedInInquiryRoom() throws Exception {
    Long roomId = newRoomId();
    sentMessageId(hostUser, roomId, "위임 전 메시지");

    delegateLeader(inquirerUser, inquirerBand, inquirerMember).andExpect(status().isOk());

    mockMvc
        .perform(
            get("/api/v1/chat-rooms/{roomId}/messages", roomId)
                .header(HttpHeaders.AUTHORIZATION, bearer(hostUser)))
        .andExpect(jsonPath("$.data.messages[0].type").value("SYSTEM"))
        .andExpect(jsonPath("$.data.messages[0].systemType").value("LEADER_CHANGED"))
        .andExpect(jsonPath("$.data.messages[0].subjectUserId").value(inquirerMember))
        .andExpect(jsonPath("$.data.messages[0].subjectBandId").value(inquirerBand))
        .andExpect(jsonPath("$.data.messages[0].senderUserId").doesNotExist());

    // 새 대표자는 메시지함에서 방을 보고, 위임 전 대화까지 읽고, 보낼 수 있다
    listRooms(inquirerMember)
        .andExpect(jsonPath("$.data.totalElements").value(1))
        .andExpect(jsonPath("$.data.content[0].chatRoomId").value(roomId));
    mockMvc
        .perform(
            get("/api/v1/chat-rooms/{roomId}/messages", roomId)
                .header(HttpHeaders.AUTHORIZATION, bearer(inquirerMember)))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.messages[1].content").value("위임 전 메시지"));
    send(inquirerMember, roomId, "새 대표자입니다").andExpect(status().isCreated());

    // 이전 대표자는 팀원이 되어 방이 사라진다
    listRooms(inquirerUser).andExpect(jsonPath("$.data.totalElements").value(0));
    mockMvc
        .perform(
            get("/api/v1/chat-rooms/{roomId}", roomId)
                .header(HttpHeaders.AUTHORIZATION, bearer(inquirerUser)))
        .andExpect(status().isForbidden());
    send(inquirerUser, roomId, "아직 보낼 수 있나요").andExpect(status().isForbidden());
  }

  @Test
  @DisplayName("대표자 변경 안내는 공연 채팅방에도 남고, 상대 팀에게는 안 읽은 메시지로 잡힌다")
  void leaderDelegatedInConcertRoom() throws Exception {
    Inquiry inquiry = newInquiry();
    answer(hostUser, inquiry.roomId(), "accept").andExpect(status().isOk());
    Long concertRoomId =
        longAt(concertRoom(hostUser, inquiry.concertId()).andReturn(), "$.data.chatRoomId");

    delegateLeader(inquirerUser, inquirerBand, inquirerMember).andExpect(status().isOk());

    listRooms(hostUser, "CONCERT")
        .andExpect(jsonPath("$.data.content[0].chatRoomId").value(concertRoomId))
        .andExpect(jsonPath("$.data.content[0].lastMessage.systemType").value("LEADER_CHANGED"))
        .andExpect(jsonPath("$.data.content[0].unreadCount").value(1));
    // 같은 밴드의 문의방에도 남는다
    listRooms(hostUser, "RECEIVED")
        .andExpect(jsonPath("$.data.content[0].chatRoomId").value(inquiry.roomId()))
        .andExpect(jsonPath("$.data.content[0].lastMessage.systemType").value("LEADER_CHANGED"));
  }

  @Test
  @DisplayName("다른 밴드의 대표자가 바뀌면 이 밴드와 상관없는 방에는 안내가 남지 않는다")
  void leaderDelegatedOnlyInBandRooms() throws Exception {
    Long roomId = newRoomId();
    // 외부 밴드에 팀원을 하나 넣어 위임할 대상을 만든다
    User outsiderMember = userRepository.save(User.signUp());
    Band outsider = bandRepository.findById(outsiderBand).orElseThrow();
    bandMemberRepository.save(BandMember.member(outsider, outsiderMember, LocalDateTime.now()));

    delegateLeader(outsiderUser, outsiderBand, outsiderMember.getId()).andExpect(status().isOk());

    mockMvc
        .perform(
            get("/api/v1/chat-rooms/{roomId}/messages", roomId)
                .header(HttpHeaders.AUTHORIZATION, bearer(hostUser)))
        .andExpect(jsonPath("$.data.messages").isEmpty());
  }

  @Test
  @DisplayName("채팅방 알림을 끄면 메시지함·방 상세에 muted로 보이고, 다시 켤 수 있다")
  void muteAndUnmute() throws Exception {
    Long roomId = newRoomId();
    listRooms(inquirerUser).andExpect(jsonPath("$.data.content[0].muted").value(false));

    changeNotification(inquirerUser, roomId, true).andExpect(status().isOk());

    listRooms(inquirerUser).andExpect(jsonPath("$.data.content[0].muted").value(true));
    mockMvc
        .perform(
            get("/api/v1/chat-rooms/{roomId}", roomId)
                .header(HttpHeaders.AUTHORIZATION, bearer(inquirerUser)))
        .andExpect(jsonPath("$.data.muted").value(true));

    changeNotification(inquirerUser, roomId, false).andExpect(status().isOk());
    listRooms(inquirerUser).andExpect(jsonPath("$.data.content[0].muted").value(false));
  }

  @Test
  @DisplayName("알림 끄기는 사람마다 따로이고, 공연 채팅방 팀원도 끌 수 있다. 끈 방도 안 읽은 수는 센다")
  void muteIsPerUser() throws Exception {
    Long roomId = newConcertRoomId(FAR_FUTURE);

    changeNotification(inquirerMember, roomId, true).andExpect(status().isOk());
    sentMessageId(hostUser, roomId, "알림 꺼도 안 읽은 수는 올라가요");

    listRooms(inquirerMember, "CONCERT")
        .andExpect(jsonPath("$.data.content[0].muted").value(true))
        .andExpect(jsonPath("$.data.content[0].unreadCount").value(1));
    listRooms(inquirerUser, "CONCERT").andExpect(jsonPath("$.data.content[0].muted").value(false));
  }

  @Test
  @DisplayName("방의 멤버가 아니면 알림을 끌 수 없고(403), muted가 없으면 400")
  void muteRejected() throws Exception {
    Long roomId = newRoomId();

    changeNotification(outsiderUser, roomId, true).andExpect(status().isForbidden());
    mockMvc
        .perform(
            patch("/api/v1/chat-rooms/{roomId}/notification", roomId)
                .header(HttpHeaders.AUTHORIZATION, bearer(inquirerUser))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{}"))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("COMMON_004"));
  }

  @Test
  @DisplayName("두 팀 모두의 대표자가 보내면 메시지에 두 팀이 같이 표시된다 (#30)")
  void bothLeadersShowBothBands() throws Exception {
    Band secondBand = bandRepository.save(BandFixture.band());
    bandMemberRepository.save(
        BandMember.leader(
            secondBand, userRepository.findById(inquirerUser).orElseThrow(), LocalDateTime.now()));
    Long roomId =
        longAt(
            bandInquire(inquirerUser, secondBand.getId(), inquirerBand).andReturn(),
            "$.data.chatRoomId");

    sentMessageId(inquirerUser, roomId, "두 팀 대표로 보내요");

    mockMvc
        .perform(
            get("/api/v1/chat-rooms/{roomId}/messages", roomId)
                .header(HttpHeaders.AUTHORIZATION, bearer(inquirerUser)))
        .andExpect(jsonPath("$.data.messages[0].senderBands.length()").value(2))
        .andExpect(
            jsonPath("$.data.messages[0].senderBands[*].bandId")
                .value(
                    Matchers.containsInAnyOrder(
                        inquirerBand.intValue(), secondBand.getId().intValue())));
  }

  @Test
  @DisplayName("채팅방을 신고하면 상대 밴드와 신고 시점의 마지막 메시지가 저장되고, 같은 방도 다시 신고할 수 있다")
  void reportChatRoom() throws Exception {
    Long roomId = newRoomId();
    Long lastMessageId = sentMessageId(hostUser, roomId, "문제의 메시지");

    MvcResult first =
        report(inquirerUser, roomId, "{\"reason\": \"ABUSE_HARASSMENT\"}")
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.data.reportId").exists())
            .andReturn();
    report(inquirerUser, roomId, "{\"reason\": \"ETC\", \"detail\": \"계좌이체 요구\"}")
        .andExpect(status().isCreated());

    Report saved = reportRepository.findById(longAt(first, "$.data.reportId")).orElseThrow();
    assertThat(saved.getReporterUserId()).isEqualTo(inquirerUser);
    assertThat(saved.getTargetType()).isEqualTo(ReportTargetType.CHAT_ROOM);
    assertThat(saved.getTargetId()).isEqualTo(roomId);
    assertThat(saved.getReportedBandId()).isEqualTo(hostBand);
    assertThat(saved.getChatLastMessageId()).isEqualTo(lastMessageId);
  }

  @Test
  @DisplayName("공연 채팅방은 팀원도 신고할 수 있고, 문의방 팀원과 방의 밴드가 아니면 403")
  void reportPermission() throws Exception {
    Long inquiryRoomId = newRoomId();
    Long concertRoomId = newConcertRoomId(FAR_FUTURE);

    report(inquirerMember, concertRoomId, "{\"reason\": \"SPAM_AD\"}")
        .andExpect(status().isCreated());
    report(inquirerMember, inquiryRoomId, "{\"reason\": \"SPAM_AD\"}")
        .andExpect(status().isForbidden());
    report(outsiderUser, inquiryRoomId, "{\"reason\": \"SPAM_AD\"}")
        .andExpect(status().isForbidden());
  }

  @Test
  @DisplayName("기타에 내용이 없으면 400 REPORT_001, 사유가 없으면 400 COMMON_004")
  void reportValidation() throws Exception {
    Long roomId = newRoomId();

    report(inquirerUser, roomId, "{\"reason\": \"ETC\"}")
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("REPORT_001"));
    report(inquirerUser, roomId, "{}")
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("COMMON_004"));
  }

  @Test
  @DisplayName("금지어가 들어 있으면 400 MODERATION_001이고 메시지가 저장되지 않는다")
  void bannedWordRejected() throws Exception {
    Long roomId = newRoomId();
    BannedWord word = bannedWordRepository.save(BannedWord.of("채팅금지어테스트"));
    try {
      mockMvc
          .perform(
              post("/api/v1/chat-rooms/{roomId}/messages", roomId)
                  .header(HttpHeaders.AUTHORIZATION, bearer(inquirerUser))
                  .contentType(MediaType.APPLICATION_JSON)
                  .content("{\"content\": \"이건 채팅 금지어 테스트예요\"}"))
          .andExpect(status().isBadRequest())
          .andExpect(jsonPath("$.code").value("MODERATION_001"));

      mockMvc
          .perform(
              get("/api/v1/chat-rooms/{roomId}/messages", roomId)
                  .header(HttpHeaders.AUTHORIZATION, bearer(inquirerUser)))
          .andExpect(jsonPath("$.data.messages").isEmpty());
    } finally {
      bannedWordRepository.delete(word);
    }
  }

  @Test
  @DisplayName("방 상세에 차단 대상(상대 밴드 대표자)이 보인다")
  void blockTargetInDetail() throws Exception {
    Long roomId = newRoomId();

    mockMvc
        .perform(
            get("/api/v1/chat-rooms/{roomId}", roomId)
                .header(HttpHeaders.AUTHORIZATION, bearer(inquirerUser)))
        .andExpect(jsonPath("$.data.blockTarget.bandId").value(hostBand))
        .andExpect(jsonPath("$.data.blockTarget.userId").value(hostUser));
  }

  @Test
  @DisplayName("차단하면 차단한 사람의 메시지함에서 방이 사라지고, 상대가 보내도 다시 나타나지 않는다. 상대 쪽은 그대로")
  void blockHidesRoom() throws Exception {
    Long roomId = newRoomId();

    block(inquirerUser, roomId).andExpect(status().isOk());
    sentMessageId(hostUser, roomId, "차단된 줄 모르고 보내요");

    listRooms(inquirerUser).andExpect(jsonPath("$.data.content").isEmpty());
    listRooms(hostUser).andExpect(jsonPath("$.data.content[0].chatRoomId").value(roomId));
  }

  @Test
  @DisplayName("차단한 사이에는 서로 새 문의를 보낼 수 없다")
  void blockedPairCannotInquire() throws Exception {
    Long roomId = newRoomId();
    block(inquirerUser, roomId).andExpect(status().isOk());

    // 차단한 쪽: 같은 밴드에 다시 문의
    bandInquire(inquirerUser, hostBand, inquirerBand)
        .andExpect(status().isForbidden())
        .andExpect(jsonPath("$.code").value("CHAT_012"));
    // 차단당한 쪽: 차단한 사람의 밴드에 문의
    bandInquire(hostUser, inquirerBand, hostBand)
        .andExpect(status().isForbidden())
        .andExpect(jsonPath("$.code").value("CHAT_013"));
  }

  @Test
  @DisplayName("방의 멤버가 아니면 차단할 수 없다 (403)")
  void blockRejected() throws Exception {
    Long roomId = newRoomId();

    block(outsiderUser, roomId).andExpect(status().isForbidden());
  }

  @Test
  @DisplayName("공연 채팅방은 차단할 수 없고 (400 CHAT_010), 방 상세에 차단 대상도 없다")
  void concertRoomNotBlockable() throws Exception {
    Long roomId = newConcertRoomId(FAR_FUTURE);

    block(hostUser, roomId)
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("CHAT_010"));
    mockMvc
        .perform(
            get("/api/v1/chat-rooms/{roomId}", roomId)
                .header(HttpHeaders.AUTHORIZATION, bearer(hostUser)))
        .andExpect(jsonPath("$.data.blockTarget").doesNotExist());
  }

  @Test
  @DisplayName("문의방을 나간 뒤 같은 공고에 다시 문의하면 새 채팅방이 생기고 새 문의 알림이 간다 (#22)")
  void inquireAgainAfterLeave() throws Exception {
    Long postId = savedPostId();
    Long oldRoomId =
        longAt(inquire(inquirerUser, postId, inquirerBand).andReturn(), "$.data.chatRoomId");
    leave(inquirerUser, oldRoomId).andExpect(status().isOk());

    MvcResult again =
        inquire(inquirerUser, postId, inquirerBand)
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.data.created").value(true))
            .andReturn();
    Long againRoomId = longAt(again, "$.data.chatRoomId");

    assertThat(againRoomId).isNotEqualTo(oldRoomId);
    listRooms(inquirerUser)
        .andExpect(jsonPath("$.data.totalElements").value(1))
        .andExpect(jsonPath("$.data.content[0].chatRoomId").value(againRoomId));
    // 받은 쪽에는 상대가 나간 이전 방과 새 방이 함께 보인다
    listRooms(hostUser, "RECEIVED").andExpect(jsonPath("$.data.totalElements").value(2));
    assertThat(events.stream(InquiryCreatedEvent.class)).hasSize(2);
  }

  @Test
  @DisplayName("받은 쪽이 나간 뒤 같은 공고에 다시 문의해도 새 채팅방이 생긴다 (#22)")
  void inquireAgainAfterCounterpartLeft() throws Exception {
    Long postId = savedPostId();
    Long oldRoomId =
        longAt(inquire(inquirerUser, postId, inquirerBand).andReturn(), "$.data.chatRoomId");
    leave(hostUser, oldRoomId).andExpect(status().isOk());

    MvcResult again =
        inquire(inquirerUser, postId, inquirerBand).andExpect(status().isCreated()).andReturn();

    assertThat(longAt(again, "$.data.chatRoomId")).isNotEqualTo(oldRoomId);
    // 문의한 쪽에는 상대가 나간 이전 방과 새 방이 함께 보인다
    listRooms(inquirerUser, "SENT").andExpect(jsonPath("$.data.totalElements").value(2));
    listRooms(hostUser).andExpect(jsonPath("$.data.totalElements").value(1));
  }

  @Test
  @DisplayName("나간 밴드 프로필 문의방은 같은 프로필에 다시 문의하면 새 채팅방이 생긴다 (#22)")
  void bandInquiryAgainAfterLeave() throws Exception {
    Long oldRoomId = newBandInquiryRoomId();
    leave(inquirerUser, oldRoomId).andExpect(status().isOk());

    MvcResult again =
        bandInquire(inquirerUser, hostBand, inquirerBand)
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.data.created").value(true))
            .andReturn();

    assertThat(longAt(again, "$.data.chatRoomId")).isNotEqualTo(oldRoomId);
    listRooms(inquirerUser).andExpect(jsonPath("$.data.totalElements").value(1));
  }

  private record Inquiry(Long roomId, Long concertId) {}

  private Inquiry newInquiry() throws Exception {
    return newInquiry(FAR_FUTURE);
  }

  private Inquiry newInquiry(LocalDate performDate) throws Exception {
    Concert concert = savedConcert(hostBand, performDate);
    Long postId = recruitPostRepository.save(RecruitPostFixture.recruitPost(concert)).getId();
    Long roomId =
        longAt(inquire(inquirerUser, postId, inquirerBand).andReturn(), "$.data.chatRoomId");
    return new Inquiry(roomId, concert.getId());
  }

  // 공연일을 정해 공연 채팅방을 만든다 (문의 → 수락). 끝난 공연은 수락이 막히므로
  // 수락할 때는 먼 미래로 두고, 방을 만든 뒤에 공연일을 바꾼다
  private Long newConcertRoomId(LocalDate performDate) throws Exception {
    Inquiry inquiry = newInquiry(FAR_FUTURE);
    answer(hostUser, inquiry.roomId(), "accept").andExpect(status().isOk());
    Concert concert = concertRepository.findById(inquiry.concertId()).orElseThrow();
    ReflectionTestUtils.setField(concert, "performDate", performDate);
    concertRepository.save(concert);
    return longAt(concertRoom(hostUser, inquiry.concertId()).andReturn(), "$.data.chatRoomId");
  }

  private ResultActions answer(Long userId, Long roomId, String action) throws Exception {
    return mockMvc.perform(
        post("/api/v1/chat-rooms/{roomId}/{action}", roomId, action)
            .header(HttpHeaders.AUTHORIZATION, bearer(userId)));
  }

  private ResultActions listRooms(Long userId) throws Exception {
    return mockMvc.perform(
        get("/api/v1/chat-rooms").header(HttpHeaders.AUTHORIZATION, bearer(userId)));
  }

  private ResultActions listRooms(Long userId, String tab) throws Exception {
    return mockMvc.perform(
        get("/api/v1/chat-rooms")
            .param("tab", tab)
            .header(HttpHeaders.AUTHORIZATION, bearer(userId)));
  }

  private ResultActions leave(Long userId, Long roomId) throws Exception {
    return mockMvc.perform(
        post("/api/v1/chat-rooms/{roomId}/leave", roomId)
            .header(HttpHeaders.AUTHORIZATION, bearer(userId)));
  }

  private ResultActions bandInquire(Long userId, Long targetBandId, Long bandId) throws Exception {
    return mockMvc.perform(
        post("/api/v1/chat-rooms/band-inquiries")
            .header(HttpHeaders.AUTHORIZATION, bearer(userId))
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"targetBandId\": %d, \"bandId\": %d}".formatted(targetBandId, bandId)));
  }

  // 문의 밴드가 주최자 밴드 프로필에 문의한 방
  private Long newBandInquiryRoomId() throws Exception {
    return longAt(
        bandInquire(inquirerUser, hostBand, inquirerBand).andReturn(), "$.data.chatRoomId");
  }

  private ResultActions concertRoom(Long userId, Long concertId) throws Exception {
    return mockMvc.perform(
        get("/api/v1/chat-rooms/concerts/{concertId}", concertId)
            .header(HttpHeaders.AUTHORIZATION, bearer(userId)));
  }

  private ResultActions delegateLeader(Long leaderUserId, Long bandId, Long nextLeaderUserId)
      throws Exception {
    return mockMvc.perform(
        put("/api/v1/bands/{bandId}/leader", bandId)
            .header(HttpHeaders.AUTHORIZATION, bearer(leaderUserId))
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"userId\": %d}".formatted(nextLeaderUserId)));
  }

  private ResultActions changeNotification(Long userId, Long roomId, boolean muted)
      throws Exception {
    return mockMvc.perform(
        patch("/api/v1/chat-rooms/{roomId}/notification", roomId)
            .header(HttpHeaders.AUTHORIZATION, bearer(userId))
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"muted\": %s}".formatted(muted)));
  }

  private ResultActions report(Long userId, Long roomId, String body) throws Exception {
    return mockMvc.perform(
        post("/api/v1/chat-rooms/{roomId}/reports", roomId)
            .header(HttpHeaders.AUTHORIZATION, bearer(userId))
            .contentType(MediaType.APPLICATION_JSON)
            .content(body));
  }

  private ResultActions block(Long userId, Long roomId) throws Exception {
    return mockMvc.perform(
        post("/api/v1/chat-rooms/{roomId}/block", roomId)
            .header(HttpHeaders.AUTHORIZATION, bearer(userId)));
  }
}
