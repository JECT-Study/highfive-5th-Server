package com.ject.highfive.chat.controller;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.ject.highfive.concert.entity.Concert;
import com.ject.highfive.concert.repository.ConcertRepository;
import com.ject.highfive.global.security.jwt.JwtTokenProvider;
import com.ject.highfive.recruit.repository.RecruitPostRepository;
import com.ject.highfive.support.ConcertFixture;
import com.ject.highfive.support.RecruitPostFixture;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.ResultActions;

// 문의하기·메시지·상세를 실제 DB(H2)까지 거쳐 확인한다. 밴드는 임시 목록(밴드 N의 대표자 = 사용자 N)을 쓴다.
// 테스트끼리 DB를 공유하므로 테스트마다 새 공연·공고를 만든다
@SpringBootTest
@AutoConfigureMockMvc
class ChatApiTest {

  private static final Long HOST_USER = 3L; // 임시 밴드 3 = ConcertFixture.HOST_BAND_ID
  private static final Long HOST_BAND = ConcertFixture.HOST_BAND_ID;
  private static final Long INQUIRER_USER = 2L;
  private static final Long INQUIRER_BAND = 2L;
  private static final Long OUTSIDER_USER = 4L;

  @Autowired MockMvc mockMvc;
  @Autowired JwtTokenProvider jwtTokenProvider;
  @Autowired ConcertRepository concertRepository;
  @Autowired RecruitPostRepository recruitPostRepository;

  private Long savedPostId() {
    Concert concert = concertRepository.save(ConcertFixture.concert());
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
        inquire(INQUIRER_USER, savedPostId(), INQUIRER_BAND).andReturn(), "$.data.chatRoomId");
  }

  private ResultActions send(Long userId, Long roomId, String content) throws Exception {
    return mockMvc.perform(
        post("/api/v1/chat-rooms/{roomId}/messages", roomId)
            .header(HttpHeaders.AUTHORIZATION, bearer(userId))
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"content\": \"%s\"}".formatted(content)));
  }

  @Test
  @DisplayName("처음 문의하면 201로 방을 만들고, 같은 문의는 200으로 기존 방을 돌려준다")
  void inquireCreatesThenReuses() throws Exception {
    Long postId = savedPostId();

    MvcResult first =
        inquire(INQUIRER_USER, postId, INQUIRER_BAND)
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.status").value(201))
            .andExpect(jsonPath("$.data.created").value(true))
            .andReturn();
    Long roomId = longAt(first, "$.data.chatRoomId");

    inquire(INQUIRER_USER, postId, INQUIRER_BAND)
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.created").value(false))
        .andExpect(jsonPath("$.data.chatRoomId").value(roomId));
  }

  @Test
  @DisplayName("우리 밴드의 공고에는 문의할 수 없다 (400 CHAT_002)")
  void sameBandInquiry() throws Exception {
    inquire(HOST_USER, savedPostId(), HOST_BAND)
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("CHAT_002"));
  }

  @Test
  @DisplayName("내가 대표자가 아닌 밴드로는 문의할 수 없다 (403)")
  void notLeaderBand() throws Exception {
    inquire(INQUIRER_USER, savedPostId(), 4L).andExpect(status().isForbidden());
  }

  @Test
  @DisplayName("없는 공고에는 문의할 수 없다 (404 RECRUIT_001)")
  void missingPost() throws Exception {
    inquire(INQUIRER_USER, Long.MAX_VALUE, INQUIRER_BAND)
        .andExpect(status().isNotFound())
        .andExpect(jsonPath("$.code").value("RECRUIT_001"));
  }

  @Test
  @DisplayName("양쪽 밴드의 대표자는 메시지를 보내고, 다른 밴드 사용자는 보내지도 보지도 못한다")
  void sendAndAccess() throws Exception {
    Long roomId = newRoomId();

    send(INQUIRER_USER, roomId, "안녕하세요")
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.data.type").value("TEXT"))
        .andExpect(jsonPath("$.data.senderUserId").value(INQUIRER_USER))
        .andExpect(jsonPath("$.data.senderBandId").value(INQUIRER_BAND))
        .andExpect(jsonPath("$.data.content").value("안녕하세요"));
    send(HOST_USER, roomId, "반갑습니다")
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.data.senderBandId").value(HOST_BAND));

    send(OUTSIDER_USER, roomId, "끼어들기").andExpect(status().isForbidden());
    mockMvc
        .perform(
            get("/api/v1/chat-rooms/{roomId}/messages", roomId)
                .header(HttpHeaders.AUTHORIZATION, bearer(OUTSIDER_USER)))
        .andExpect(status().isForbidden());
  }

  @Test
  @DisplayName("빈 메시지는 보낼 수 없다 (400)")
  void blankMessage() throws Exception {
    send(INQUIRER_USER, newRoomId(), " ").andExpect(status().isBadRequest());
  }

  @Test
  @DisplayName("메시지 목록은 최신순이고, nextCursor로 이전 메시지를 더 불러온다")
  void listWithCursor() throws Exception {
    Long roomId = newRoomId();
    send(INQUIRER_USER, roomId, "하나");
    send(HOST_USER, roomId, "둘");
    send(INQUIRER_USER, roomId, "셋");

    MvcResult firstPage =
        mockMvc
            .perform(
                get("/api/v1/chat-rooms/{roomId}/messages", roomId)
                    .param("size", "2")
                    .header(HttpHeaders.AUTHORIZATION, bearer(INQUIRER_USER)))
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
                .header(HttpHeaders.AUTHORIZATION, bearer(HOST_USER)))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.messages.length()").value(1))
        .andExpect(jsonPath("$.data.messages[0].content").value("하나"))
        .andExpect(jsonPath("$.data.hasNext").value(false))
        .andExpect(jsonPath("$.data.nextCursor").doesNotExist());
  }

  @Test
  @DisplayName("방 상세: 공고 밴드 대표자에게만 수락 버튼이 보이고, 양쪽 모두 입력할 수 있다")
  void detail() throws Exception {
    Long roomId = newRoomId();

    mockMvc
        .perform(
            get("/api/v1/chat-rooms/{roomId}", roomId)
                .header(HttpHeaders.AUTHORIZATION, bearer(HOST_USER)))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.inquiryStatus").value("PENDING"))
        .andExpect(jsonPath("$.data.targetBand.bandId").value(HOST_BAND))
        .andExpect(jsonPath("$.data.targetBand.name").value("소음공장"))
        .andExpect(jsonPath("$.data.inquirerBand.name").value("노을"))
        .andExpect(jsonPath("$.data.concertTitle").value("겨울 합동공연"))
        .andExpect(jsonPath("$.data.myBandIds[0]").value(HOST_BAND))
        .andExpect(jsonPath("$.data.canWrite").value(true))
        .andExpect(jsonPath("$.data.canAnswer").value(true));

    mockMvc
        .perform(
            get("/api/v1/chat-rooms/{roomId}", roomId)
                .header(HttpHeaders.AUTHORIZATION, bearer(INQUIRER_USER)))
        .andExpect(jsonPath("$.data.canWrite").value(true))
        .andExpect(jsonPath("$.data.canAnswer").value(false));
  }

  @Test
  @DisplayName("없는 방은 404 CHAT_001")
  void missingRoom() throws Exception {
    mockMvc
        .perform(
            get("/api/v1/chat-rooms/{roomId}", Long.MAX_VALUE)
                .header(HttpHeaders.AUTHORIZATION, bearer(INQUIRER_USER)))
        .andExpect(status().isNotFound())
        .andExpect(jsonPath("$.code").value("CHAT_001"));
  }
}
