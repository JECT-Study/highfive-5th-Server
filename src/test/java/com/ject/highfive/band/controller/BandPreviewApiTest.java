package com.ject.highfive.band.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.ject.highfive.band.entity.Band;
import com.ject.highfive.band.entity.BandMember;
import com.ject.highfive.band.entity.BandMemberStatus;
import com.ject.highfive.band.repository.BandMemberRepository;
import com.ject.highfive.band.repository.BandRepository;
import com.ject.highfive.global.security.jwt.JwtTokenProvider;
import com.ject.highfive.user.entity.User;
import com.ject.highfive.user.repository.UserRepository;
import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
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

// 방 코드 합류 전 밴드 확인 조회를 실제 DB(H2)까지 거쳐 확인한다
@SpringBootTest
@AutoConfigureMockMvc
class BandPreviewApiTest {

  private static final AtomicInteger SEQUENCE = new AtomicInteger();
  private static final JsonMapper JSON = JsonMapper.builder().build();

  @Autowired MockMvc mockMvc;
  @Autowired JwtTokenProvider jwtTokenProvider;
  @Autowired UserRepository userRepository;
  @Autowired BandRepository bandRepository;
  @Autowired BandMemberRepository bandMemberRepository;

  private User newUserWithProfile(String prefix) {
    User user = User.signUp();
    user.updateProfile(prefix + SEQUENCE.incrementAndGet(), null);
    return userRepository.save(user);
  }

  private String bearer(Long userId) {
    return "Bearer " + jwtTokenProvider.createAccessToken(userId);
  }

  private JsonNode createBand(
      Long leaderId,
      String name,
      List<String> genreCodes,
      String genreCustomName,
      String careerLevel,
      String introduction,
      String profileImageUrl)
      throws Exception {
    Map<String, Object> body = new LinkedHashMap<>();
    body.put("name", name);
    body.put("genreCodes", genreCodes);
    if (genreCustomName != null) {
      body.put("genreCustomName", genreCustomName);
    }
    body.put("positionCodes", List.of("VOCAL"));
    body.put("careerLevel", careerLevel);
    body.put("regionCode", "SEOUL");
    body.put("districtCodes", List.of("11440"));
    body.put("introduction", introduction);
    if (profileImageUrl != null) {
      body.put("profileImageUrl", profileImageUrl);
    }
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

  private ResultActions preview(Long userId, String inviteCode) throws Exception {
    return mockMvc.perform(
        get("/api/v1/bands/preview")
            .header(HttpHeaders.AUTHORIZATION, bearer(userId))
            .param("inviteCode", inviteCode));
  }

  private ResultActions join(Long userId, String inviteCode) throws Exception {
    return mockMvc.perform(
        post("/api/v1/bands/join")
            .header(HttpHeaders.AUTHORIZATION, bearer(userId))
            .contentType(MediaType.APPLICATION_JSON)
            .content(JSON.writeValueAsString(Map.of("inviteCode", inviteCode))));
  }

  @Test
  @DisplayName("방 코드로 밴드 정보를 조회하며(소문자·앞뒤 공백 허용) 합류 처리는 하지 않는다")
  void previewsBandWithoutJoining() throws Exception {
    User leader = newUserWithProfile("대표");
    String bandName = "확인밴드" + SEQUENCE.incrementAndGet();
    JsonNode created =
        createBand(
            leader.getId(),
            bandName,
            List.of("ROCK", "ETC"),
            "모던록",
            "Y1_TO_3",
            "주말마다 합주하는 밴드입니다.",
            "https://example.com/dev/bands/photo.jpg");
    long bandId = created.get("bandId").asLong();
    String code = created.get("inviteCode").asText();
    User viewer = newUserWithProfile("조회");

    preview(viewer.getId(), " " + code.toLowerCase(Locale.ROOT) + " ")
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.code").value("COMMON_000"))
        .andExpect(jsonPath("$.data.bandId").value(bandId))
        .andExpect(jsonPath("$.data.name").value(bandName))
        .andExpect(
            jsonPath("$.data.profileImageUrl").value("https://example.com/dev/bands/photo.jpg"))
        .andExpect(jsonPath("$.data.leaderNickname").value(leader.getNickname()))
        .andExpect(jsonPath("$.data.genreCodes[0]").value("ROCK"))
        .andExpect(jsonPath("$.data.genreCodes[1]").value("ETC"))
        .andExpect(jsonPath("$.data.genreCodes.length()").value(2))
        .andExpect(jsonPath("$.data.genreCustomName").value("모던록"))
        .andExpect(jsonPath("$.data.careerLevel").value("Y1_TO_3"))
        .andExpect(jsonPath("$.data.introduction").value("주말마다 합주하는 밴드입니다."));

    assertThat(bandMemberRepository.findByBandIdAndUserId(bandId, viewer.getId())).isEmpty();
    mockMvc
        .perform(get("/api/v1/users/me").header(HttpHeaders.AUTHORIZATION, bearer(viewer.getId())))
        .andExpect(jsonPath("$.data.hasBand").value(false))
        .andExpect(jsonPath("$.data.nextStep").value("BAND_START"));
  }

  @Test
  @DisplayName("대표 사진·장르 직접 입력 값이 없으면 null로 내려주고, 복사한 탭·줄바꿈도 허용한다")
  void preservesNullFieldsAndAcceptsCopiedWhitespace() throws Exception {
    User leader = newUserWithProfile("대표");
    JsonNode created =
        createBand(
            leader.getId(),
            "널확인" + SEQUENCE.incrementAndGet(),
            List.of("INDIE"),
            null,
            "UNDER_1Y",
            "소개글",
            null);
    String code = created.get("inviteCode").asText();

    preview(newUserWithProfile("조회").getId(), "\t\n" + code + "\n")
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.profileImageUrl").value(nullValue()))
        .andExpect(jsonPath("$.data.genreCustomName").value(nullValue()))
        .andExpect(jsonPath("$.data.leaderNickname").value(leader.getNickname()));
  }

  @Test
  @DisplayName("대표자를 위임한 뒤에는 새 대표자 닉네임을 돌려준다")
  void returnsCurrentLeaderNicknameAfterDelegation() throws Exception {
    User firstLeader = newUserWithProfile("초대");
    User nextLeader = newUserWithProfile("새대표");
    JsonNode created =
        createBand(
            firstLeader.getId(),
            "위임밴드" + SEQUENCE.incrementAndGet(),
            List.of("ROCK"),
            null,
            "OVER_3Y",
            "소개",
            null);
    long bandId = created.get("bandId").asLong();
    String code = created.get("inviteCode").asText();
    join(nextLeader.getId(), code).andExpect(status().isOk());
    mockMvc
        .perform(
            put("/api/v1/bands/{bandId}/leader", bandId)
                .header(HttpHeaders.AUTHORIZATION, bearer(firstLeader.getId()))
                .contentType(MediaType.APPLICATION_JSON)
                .content(JSON.writeValueAsString(Map.of("userId", nextLeader.getId()))))
        .andExpect(status().isOk());

    preview(newUserWithProfile("조회").getId(), code)
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.leaderNickname").value(nextLeader.getNickname()));
  }

  @Test
  @DisplayName("나갔던 밴드는 다시 합류할 수 있으므로 조회할 수 있고 상태도 바뀌지 않는다")
  void leftMemberCanPreview() throws Exception {
    User leader = newUserWithProfile("대표");
    JsonNode created =
        createBand(
            leader.getId(),
            "재합류" + SEQUENCE.incrementAndGet(),
            List.of("POP"),
            null,
            "UNDER_1Y",
            "소개",
            null);
    long bandId = created.get("bandId").asLong();
    String code = created.get("inviteCode").asText();
    User memberUser = newUserWithProfile("이탈");
    join(memberUser.getId(), code).andExpect(status().isOk());
    BandMember member =
        bandMemberRepository.findByBandIdAndUserId(bandId, memberUser.getId()).orElseThrow();
    ReflectionTestUtils.setField(member, "status", BandMemberStatus.LEFT);
    ReflectionTestUtils.setField(member, "leftAt", LocalDateTime.of(2026, 11, 1, 0, 0));
    bandMemberRepository.saveAndFlush(member);

    preview(memberUser.getId(), code)
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.bandId").value(bandId));

    BandMember unchanged =
        bandMemberRepository.findByBandIdAndUserId(bandId, memberUser.getId()).orElseThrow();
    assertThat(unchanged.getStatus()).isEqualTo(BandMemberStatus.LEFT);
  }

  @Test
  @DisplayName("이미 합류한 밴드(대표자 본인 포함)를 조회하면 409 BAND_003")
  void alreadyJoinedIsConflict() throws Exception {
    User leader = newUserWithProfile("대표");
    String code =
        createBand(
                leader.getId(),
                "소속밴드" + SEQUENCE.incrementAndGet(),
                List.of("ROCK"),
                null,
                "UNDER_1Y",
                "소개",
                null)
            .get("inviteCode")
            .asText();
    User member = newUserWithProfile("팀원");
    join(member.getId(), code).andExpect(status().isOk());

    preview(member.getId(), code)
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.code").value("BAND_003"));
    preview(leader.getId(), code)
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.code").value("BAND_003"));
  }

  @Test
  @DisplayName("없는 방 코드나 삭제된 밴드의 방 코드면 404 BAND_002")
  void unknownOrDeletedBandCodeIsNotFound() throws Exception {
    User leader = newUserWithProfile("대표");
    JsonNode created =
        createBand(
            leader.getId(),
            "삭제밴드" + SEQUENCE.incrementAndGet(),
            List.of("ROCK"),
            null,
            "UNDER_1Y",
            "소개",
            null);
    long bandId = created.get("bandId").asLong();
    Band band = bandRepository.findById(bandId).orElseThrow();
    band.delete(LocalDateTime.of(2026, 12, 1, 0, 0));
    bandRepository.saveAndFlush(band);
    User viewer = newUserWithProfile("조회");

    // 발급하지 않는 문자(0·O·1·I)만 써서 절대 존재하지 않는 코드
    preview(viewer.getId(), "O0I1")
        .andExpect(status().isNotFound())
        .andExpect(jsonPath("$.code").value("BAND_002"));
    preview(viewer.getId(), created.get("inviteCode").asText())
        .andExpect(status().isNotFound())
        .andExpect(jsonPath("$.code").value("BAND_002"));
  }

  @Test
  @DisplayName("토큰이 없으면 401 AUTH_001, 없는 회원의 토큰이면 401 AUTH_004")
  void requiresValidLoggedInUser() throws Exception {
    mockMvc
        .perform(get("/api/v1/bands/preview").param("inviteCode", "K7QX"))
        .andExpect(status().isUnauthorized())
        .andExpect(jsonPath("$.code").value("AUTH_001"));

    preview(Long.MAX_VALUE, "K7QX")
        .andExpect(status().isUnauthorized())
        .andExpect(jsonPath("$.code").value("AUTH_004"));
  }

  @Test
  @DisplayName("방 코드가 비었거나(공백만 포함) 4자리 영문·숫자가 아니면 COMMON_004")
  void invalidFormatIsBadRequest() throws Exception {
    Long userId = newUserWithProfile("검증").getId();
    for (String code : new String[] {"", "   ", "ABC", "ABCDE", "AB-C", "AB CD"}) {
      preview(userId, code)
          .andExpect(status().isBadRequest())
          .andExpect(jsonPath("$.code").value("COMMON_004"))
          .andExpect(jsonPath("$.errors[0].field").value("inviteCode"));
    }
  }

  @Test
  @DisplayName("형식은 맞아도 앞뒤 공백까지 20자를 넘으면 길이 제한만으로 COMMON_004")
  void tooLongInputIsBadRequest() throws Exception {
    preview(newUserWithProfile("검증").getId(), " ".repeat(20) + "ABCD")
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("COMMON_004"))
        .andExpect(jsonPath("$.errors.length()").value(1))
        .andExpect(jsonPath("$.errors[0].field").value("inviteCode"))
        .andExpect(jsonPath("$.errors[0].reason").value("방 코드는 영문·숫자 4자리여야 합니다."));
  }

  @Test
  @DisplayName("inviteCode 파라미터가 없으면 COMMON_004")
  void missingInviteCodeIsBadRequest() throws Exception {
    mockMvc
        .perform(
            get("/api/v1/bands/preview")
                .header(HttpHeaders.AUTHORIZATION, bearer(newUserWithProfile("검증").getId())))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("COMMON_004"))
        .andExpect(jsonPath("$.errors[0].field").value("inviteCode"));
  }
}
