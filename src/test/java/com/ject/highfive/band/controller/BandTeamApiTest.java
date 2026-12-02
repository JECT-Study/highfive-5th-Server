package com.ject.highfive.band.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.ject.highfive.band.entity.Band;
import com.ject.highfive.band.entity.BandMember;
import com.ject.highfive.band.entity.BandMemberStatus;
import com.ject.highfive.band.entity.BandRole;
import com.ject.highfive.band.entity.BandStatus;
import com.ject.highfive.band.repository.BandMemberRepository;
import com.ject.highfive.band.repository.BandRepository;
import com.ject.highfive.band.service.BandLeaderDelegatedEvent;
import com.ject.highfive.band.service.BandMemberRemovedEvent;
import com.ject.highfive.global.security.jwt.JwtTokenProvider;
import com.ject.highfive.user.entity.User;
import com.ject.highfive.user.repository.UserRepository;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import org.hamcrest.Matchers;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.event.ApplicationEvents;
import org.springframework.test.context.event.RecordApplicationEvents;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

// 팀원 관리(대표자 위임·팀원 내보내기)를 실제 DB(H2)까지 거쳐 확인한다. 밴드는 생성·합류 API로 만든다
@SpringBootTest
@AutoConfigureMockMvc
@RecordApplicationEvents
class BandTeamApiTest {

  private static final AtomicInteger SEQUENCE = new AtomicInteger();
  private static final JsonMapper JSON = JsonMapper.builder().build();

  @Autowired MockMvc mockMvc;
  @Autowired JwtTokenProvider jwtTokenProvider;
  @Autowired UserRepository userRepository;
  @Autowired BandRepository bandRepository;
  @Autowired BandMemberRepository bandMemberRepository;
  @Autowired ApplicationEvents events;

  // 닉네임은 UNIQUE이고 테스트끼리 H2 DB를 공유하므로 이 클래스만 쓰는 접두어를 쓴다
  private Long newUser() {
    User user = User.signUp();
    user.updateProfile("팀관리" + SEQUENCE.incrementAndGet(), null);
    return userRepository.save(user).getId();
  }

  private String bearer(Long userId) {
    return "Bearer " + jwtTokenProvider.createAccessToken(userId);
  }

  // 대표자가 밴드를 만들고 팀원들이 방 코드로 합류한 밴드의 id
  private long bandWith(Long leaderId, Long... memberIds) throws Exception {
    Map<String, Object> body = new LinkedHashMap<>();
    body.put("name", "팀관리 밴드");
    body.put("genreCodes", List.of("ROCK"));
    body.put("positionCodes", List.of("VOCAL"));
    body.put("careerLevel", "UNDER_1Y");
    body.put("memberCount", 4);
    body.put("regionCode", "SEOUL");
    body.put("districtCodes", List.of("ALL"));
    body.put("introduction", "팀원 관리 테스트");
    String response =
        mockMvc
            .perform(
                post("/api/v1/bands")
                    .header(HttpHeaders.AUTHORIZATION, bearer(leaderId))
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(JSON.writeValueAsString(body)))
            .andExpect(status().isCreated())
            .andReturn()
            .getResponse()
            .getContentAsString();
    JsonNode band = JSON.readTree(response).get("data");
    for (Long memberId : memberIds) {
      mockMvc
          .perform(
              post("/api/v1/bands/join")
                  .header(HttpHeaders.AUTHORIZATION, bearer(memberId))
                  .contentType(MediaType.APPLICATION_JSON)
                  .content(
                      JSON.writeValueAsString(
                          Map.of("inviteCode", band.get("inviteCode").asText()))))
          .andExpect(status().isOk());
    }
    return band.get("bandId").asLong();
  }

  private ResultActions delegate(Long userId, Object bandId, Long nextLeaderId) throws Exception {
    Map<String, Object> body = new LinkedHashMap<>();
    body.put("userId", nextLeaderId);
    return mockMvc.perform(
        put("/api/v1/bands/" + bandId + "/leader")
            .header(HttpHeaders.AUTHORIZATION, bearer(userId))
            .contentType(MediaType.APPLICATION_JSON)
            .content(JSON.writeValueAsString(body)));
  }

  private ResultActions remove(Long userId, Object bandId, Object memberId) throws Exception {
    return mockMvc.perform(
        delete("/api/v1/bands/" + bandId + "/members/" + memberId)
            .header(HttpHeaders.AUTHORIZATION, bearer(userId)));
  }

  private BandRole roleOf(long bandId, Long userId) {
    return bandMemberRepository.findByBandIdAndUserId(bandId, userId).orElseThrow().getRole();
  }

  @Test
  @DisplayName("위임하면 고른 팀원이 대표자, 지금 대표자는 팀원이 되고 응답·내 밴드에 바로 반영되며 이벤트가 나간다")
  void delegateLeader() throws Exception {
    Long leader = newUser();
    Long member = newUser();
    long bandId = bandWith(leader, member);

    delegate(leader, bandId, member)
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.myRole").value("MEMBER"))
        .andExpect(jsonPath("$.data.members[0].userId").value(member))
        .andExpect(jsonPath("$.data.members[0].role").value("LEADER"))
        .andExpect(jsonPath("$.data.members[1].userId").value(leader))
        .andExpect(jsonPath("$.data.members[1].role").value("MEMBER"));

    assertThat(roleOf(bandId, member)).isEqualTo(BandRole.LEADER);
    assertThat(roleOf(bandId, leader)).isEqualTo(BandRole.MEMBER);
    mockMvc
        .perform(get("/api/v1/users/me/bands").header(HttpHeaders.AUTHORIZATION, bearer(member)))
        .andExpect(jsonPath("$.data.bands[0].role").value("LEADER"));
    assertThat(events.stream(BandLeaderDelegatedEvent.class))
        .singleElement()
        .satisfies(
            event -> {
              assertThat(event.bandId()).isEqualTo(bandId);
              assertThat(event.previousLeaderUserId()).isEqualTo(leader);
              assertThat(event.newLeaderUserId()).isEqualTo(member);
            });
  }

  @Test
  @DisplayName("위임한 뒤 예전 대표자는 더 위임·내보내기를 못 하고(AUTH_005), 새 대표자가 할 수 있다")
  void formerLeaderLosesPower() throws Exception {
    Long leader = newUser();
    Long next = newUser();
    Long other = newUser();
    long bandId = bandWith(leader, next, other);
    delegate(leader, bandId, next).andExpect(status().isOk());

    delegate(leader, bandId, other)
        .andExpect(status().isForbidden())
        .andExpect(jsonPath("$.code").value("AUTH_005"));
    remove(leader, bandId, other)
        .andExpect(status().isForbidden())
        .andExpect(jsonPath("$.code").value("AUTH_005"));
    remove(next, bandId, leader).andExpect(status().isOk());
    assertThat(bandMemberRepository.findByBandIdAndUserId(bandId, leader).orElseThrow().isActive())
        .isFalse();
  }

  @Test
  @DisplayName("내보내면 LEFT가 되어 프로필·내 밴드에서 빠지고, 방 코드로 다시 합류하면 팀원으로 돌아온다")
  void removeMember() throws Exception {
    Long leader = newUser();
    Long member = newUser();
    long bandId = bandWith(leader, member);

    remove(leader, bandId, member)
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.members.length()").value(1))
        .andExpect(jsonPath("$.data.members[0].userId").value(leader));

    BandMember removed = bandMemberRepository.findByBandIdAndUserId(bandId, member).orElseThrow();
    assertThat(removed.getStatus()).isEqualTo(BandMemberStatus.LEFT);
    assertThat(removed.getLeftAt()).isNotNull();
    mockMvc
        .perform(get("/api/v1/users/me/bands").header(HttpHeaders.AUTHORIZATION, bearer(member)))
        .andExpect(jsonPath("$.data.bands.length()").value(0));
    assertThat(events.stream(BandMemberRemovedEvent.class))
        .singleElement()
        .satisfies(
            event -> {
              assertThat(event.removedUserId()).isEqualTo(member);
              assertThat(event.removedByUserId()).isEqualTo(leader);
            });

    String inviteCode = bandRepository.findById(bandId).orElseThrow().getInviteCode();
    mockMvc
        .perform(
            post("/api/v1/bands/join")
                .header(HttpHeaders.AUTHORIZATION, bearer(member))
                .contentType(MediaType.APPLICATION_JSON)
                .content(JSON.writeValueAsString(Map.of("inviteCode", inviteCode))))
        .andExpect(status().isOk());
    BandMember rejoined = bandMemberRepository.findByBandIdAndUserId(bandId, member).orElseThrow();
    assertThat(rejoined.isActive()).isTrue();
    assertThat(rejoined.getRole()).isEqualTo(BandRole.MEMBER);
  }

  @Test
  @DisplayName("팀원·외부인은 위임·내보내기 AUTH_005(자기 자신을 골라도), 없는·삭제된 밴드는 BAND_004")
  void forbiddenAndNotFound() throws Exception {
    Long leader = newUser();
    Long member = newUser();
    Long other = newUser();
    long bandId = bandWith(leader, member, other);

    delegate(member, bandId, other)
        .andExpect(status().isForbidden())
        .andExpect(jsonPath("$.code").value("AUTH_005"));
    remove(member, bandId, other)
        .andExpect(status().isForbidden())
        .andExpect(jsonPath("$.code").value("AUTH_005"));
    remove(newUser(), bandId, member)
        .andExpect(status().isForbidden())
        .andExpect(jsonPath("$.code").value("AUTH_005"));
    // 대표자가 아니면 자기 자신을 골라도 BAND_006보다 권한(AUTH_005)이 먼저다
    delegate(member, bandId, member)
        .andExpect(status().isForbidden())
        .andExpect(jsonPath("$.code").value("AUTH_005"));
    remove(member, bandId, member)
        .andExpect(status().isForbidden())
        .andExpect(jsonPath("$.code").value("AUTH_005"));
    delegate(leader, Long.MAX_VALUE, member)
        .andExpect(status().isNotFound())
        .andExpect(jsonPath("$.code").value("BAND_004"));

    Band deleted = bandRepository.findById(bandId).orElseThrow();
    ReflectionTestUtils.setField(deleted, "status", BandStatus.DELETED);
    bandRepository.saveAndFlush(deleted);
    remove(leader, bandId, member)
        .andExpect(status().isNotFound())
        .andExpect(jsonPath("$.code").value("BAND_004"));
  }

  @Test
  @DisplayName("대상이 이 밴드 팀원이 아니면(외부인·나간 팀원·없는 회원) BAND_005, 자기 자신이면 BAND_006")
  void invalidTargets() throws Exception {
    Long leader = newUser();
    Long member = newUser();
    Long outsider = newUser();
    long bandId = bandWith(leader, member);
    remove(leader, bandId, member).andExpect(status().isOk());

    for (Long target : new Long[] {outsider, member, Long.MAX_VALUE}) {
      delegate(leader, bandId, target)
          .andExpect(status().isNotFound())
          .andExpect(jsonPath("$.code").value("BAND_005"));
      remove(leader, bandId, target)
          .andExpect(status().isNotFound())
          .andExpect(jsonPath("$.code").value("BAND_005"));
    }
    delegate(leader, bandId, leader)
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("BAND_006"));
    remove(leader, bandId, leader)
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("BAND_006"));
    assertThat(roleOf(bandId, leader)).isEqualTo(BandRole.LEADER);
  }

  @Test
  @DisplayName("위임 대상 누락은 COMMON_004, 숫자가 아닌 id는 COMMON_004, 토큰이 없으면 AUTH_001")
  void invalidRequests() throws Exception {
    Long leader = newUser();
    long bandId = bandWith(leader, newUser());

    delegate(leader, bandId, null)
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("COMMON_004"))
        .andExpect(jsonPath("$.errors[0].field").value("userId"));
    remove(leader, bandId, "abc")
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("COMMON_004"));
    mockMvc
        .perform(delete("/api/v1/bands/" + bandId + "/members/1"))
        .andExpect(status().isUnauthorized())
        .andExpect(jsonPath("$.code").value("AUTH_001"));
    assertThat(events.stream(BandLeaderDelegatedEvent.class)).isEmpty();
    assertThat(events.stream(BandMemberRemovedEvent.class)).isEmpty();
  }

  @Test
  @DisplayName("위임 뒤 밴드 프로필 조회에서도 새 대표자가 맨 앞에 나온다")
  void profileShowsNewLeaderFirst() throws Exception {
    Long leader = newUser();
    Long member = newUser();
    long bandId = bandWith(leader, member);
    delegate(leader, bandId, member).andExpect(status().isOk());

    mockMvc
        .perform(get("/api/v1/bands/" + bandId).header(HttpHeaders.AUTHORIZATION, bearer(leader)))
        .andExpect(jsonPath("$.data.members[*].role").value(Matchers.contains("LEADER", "MEMBER")))
        .andExpect(jsonPath("$.data.members[0].userId").value(member));
  }
}
