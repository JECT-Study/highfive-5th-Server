package com.ject.highfive.band.controller;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.ject.highfive.band.entity.Band;
import com.ject.highfive.band.entity.BandMember;
import com.ject.highfive.band.entity.BandMemberStatus;
import com.ject.highfive.band.entity.BandStatus;
import com.ject.highfive.band.repository.BandMemberRepository;
import com.ject.highfive.band.repository.BandRepository;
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
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

// 내 밴드 목록을 실제 DB(H2)까지 거쳐 확인한다. 밴드는 생성·합류 API로 만든다
@SpringBootTest
@AutoConfigureMockMvc
class MyBandApiTest {

  private static final AtomicInteger SEQUENCE = new AtomicInteger();
  private static final JsonMapper JSON = JsonMapper.builder().build();

  @Autowired MockMvc mockMvc;
  @Autowired JwtTokenProvider jwtTokenProvider;
  @Autowired UserRepository userRepository;
  @Autowired BandRepository bandRepository;
  @Autowired BandMemberRepository bandMemberRepository;

  private Long newUserWithProfile() {
    User user = User.signUp();
    user.updateProfile("내밴드" + SEQUENCE.incrementAndGet(), null);
    return userRepository.save(user).getId();
  }

  private String bearer(Long userId) {
    return "Bearer " + jwtTokenProvider.createAccessToken(userId);
  }

  // 대표자가 밴드를 만들고 {bandId, name, inviteCode}를 돌려준다
  private JsonNode createBand(
      Long leaderId, String profileImageUrl, List<String> genreCodes, String genreCustomName)
      throws Exception {
    Map<String, Object> body = new LinkedHashMap<>();
    body.put("name", "내밴드 " + SEQUENCE.incrementAndGet());
    body.put("genreCodes", genreCodes);
    if (genreCustomName != null) {
      body.put("genreCustomName", genreCustomName);
    }
    body.put("positionCodes", List.of("VOCAL"));
    body.put("careerLevel", "UNDER_1Y");
    body.put("regionCode", "SEOUL");
    body.put("districtCodes", List.of("ALL"));
    body.put("introduction", "내 밴드 테스트");
    body.put("profileImageUrl", profileImageUrl);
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
    return JSON.readTree(response).get("data");
  }

  private JsonNode createBand(Long leaderId, String profileImageUrl) throws Exception {
    return createBand(leaderId, profileImageUrl, List.of("ROCK"), null);
  }

  private void join(Long userId, String inviteCode) throws Exception {
    mockMvc
        .perform(
            post("/api/v1/bands/join")
                .header(HttpHeaders.AUTHORIZATION, bearer(userId))
                .contentType(MediaType.APPLICATION_JSON)
                .content(JSON.writeValueAsString(Map.of("inviteCode", inviteCode))))
        .andExpect(status().isOk());
  }

  private ResultActions myBands(Long userId) throws Exception {
    return mockMvc.perform(
        get("/api/v1/users/me/bands").header(HttpHeaders.AUTHORIZATION, bearer(userId)));
  }

  @Test
  @DisplayName("만든 밴드와 합류한 밴드를 합류한 순서로, 역할·방 코드·사진·장르·팀원 수와 함께 돌려준다")
  void listsMyBandsInJoinOrder() throws Exception {
    Long userId = newUserWithProfile();
    final JsonNode mine =
        createBand(userId, "https://cdn.example.com/bands/1.jpg", List.of("ROCK", "ETC"), "모던록");
    JsonNode other = createBand(newUserWithProfile(), null, List.of("INDIE"), null);
    join(userId, other.get("inviteCode").asText());
    // 나간 팀원은 memberCount에서 제외된다
    Long leftMemberId = newUserWithProfile();
    join(leftMemberId, other.get("inviteCode").asText());
    BandMember leftMembership =
        bandMemberRepository
            .findByBandIdAndUserId(other.get("bandId").asLong(), leftMemberId)
            .orElseThrow();
    ReflectionTestUtils.setField(leftMembership, "status", BandMemberStatus.LEFT);
    bandMemberRepository.saveAndFlush(leftMembership);
    // 합류하지 않은 다른 회원의 밴드는 나오지 않는다
    createBand(newUserWithProfile(), null);

    myBands(userId)
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.bands.length()").value(2))
        .andExpect(jsonPath("$.data.bands[0].bandId").value(mine.get("bandId").asLong()))
        .andExpect(jsonPath("$.data.bands[0].name").value(mine.get("name").asText()))
        .andExpect(
            jsonPath("$.data.bands[0].profileImageUrl")
                .value("https://cdn.example.com/bands/1.jpg"))
        .andExpect(jsonPath("$.data.bands[0].role").value("LEADER"))
        .andExpect(jsonPath("$.data.bands[0].inviteCode").value(mine.get("inviteCode").asText()))
        .andExpect(jsonPath("$.data.bands[0].genreCodes[0]").value("ROCK"))
        .andExpect(jsonPath("$.data.bands[0].genreCodes[1]").value("ETC"))
        .andExpect(jsonPath("$.data.bands[0].genreCustomName").value("모던록"))
        .andExpect(jsonPath("$.data.bands[0].memberCount").value(1))
        .andExpect(jsonPath("$.data.bands[1].bandId").value(other.get("bandId").asLong()))
        .andExpect(jsonPath("$.data.bands[1].role").value("MEMBER"))
        .andExpect(jsonPath("$.data.bands[1].profileImageUrl").value(Matchers.nullValue()))
        .andExpect(jsonPath("$.data.bands[1].genreCodes[0]").value("INDIE"))
        .andExpect(jsonPath("$.data.bands[1].genreCustomName").value(Matchers.nullValue()))
        .andExpect(jsonPath("$.data.bands[1].memberCount").value(2));
  }

  @Test
  @DisplayName("속한 밴드가 없으면 빈 배열")
  void emptyWhenNoBand() throws Exception {
    myBands(newUserWithProfile())
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.bands").isArray())
        .andExpect(jsonPath("$.data.bands.length()").value(0));
  }

  @Test
  @DisplayName("나간 밴드(LEFT)와 삭제된 밴드는 목록에서 빠진다")
  void excludesLeftAndDeletedBands() throws Exception {
    Long userId = newUserWithProfile();
    JsonNode left = createBand(newUserWithProfile(), null);
    JsonNode deleted = createBand(newUserWithProfile(), null);
    JsonNode kept = createBand(newUserWithProfile(), null);
    join(userId, left.get("inviteCode").asText());
    join(userId, deleted.get("inviteCode").asText());
    join(userId, kept.get("inviteCode").asText());
    // 아직 나가기·밴드 삭제 API가 없어 DB에서 직접 상태를 바꾼다
    BandMember membership =
        bandMemberRepository
            .findByBandIdAndUserId(left.get("bandId").asLong(), userId)
            .orElseThrow();
    ReflectionTestUtils.setField(membership, "status", BandMemberStatus.LEFT);
    bandMemberRepository.saveAndFlush(membership);
    Band deletedBand = bandRepository.findById(deleted.get("bandId").asLong()).orElseThrow();
    ReflectionTestUtils.setField(deletedBand, "status", BandStatus.DELETED);
    bandRepository.saveAndFlush(deletedBand);

    myBands(userId)
        .andExpect(jsonPath("$.data.bands.length()").value(1))
        .andExpect(jsonPath("$.data.bands[0].bandId").value(kept.get("bandId").asLong()));
  }

  @Test
  @DisplayName("토큰의 회원이 없으면 AUTH_004, 토큰이 없으면 AUTH_001")
  void unknownUserOrNoToken() throws Exception {
    myBands(Long.MAX_VALUE)
        .andExpect(status().isUnauthorized())
        .andExpect(jsonPath("$.code").value("AUTH_004"));
    mockMvc
        .perform(get("/api/v1/users/me/bands"))
        .andExpect(status().isUnauthorized())
        .andExpect(jsonPath("$.code").value("AUTH_001"));
  }
}
