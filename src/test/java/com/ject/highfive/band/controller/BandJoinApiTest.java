package com.ject.highfive.band.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.ject.highfive.band.entity.BandMember;
import com.ject.highfive.band.entity.BandMemberStatus;
import com.ject.highfive.band.entity.BandRole;
import com.ject.highfive.band.repository.BandMemberRepository;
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

// 방 코드 합류를 실제 DB(H2)까지 거쳐 확인한다. 밴드는 생성 API로 만들고 응답의 방 코드를 쓴다
@SpringBootTest
@AutoConfigureMockMvc
class BandJoinApiTest {

  private static final AtomicInteger SEQUENCE = new AtomicInteger();
  private static final JsonMapper JSON = JsonMapper.builder().build();

  @Autowired MockMvc mockMvc;
  @Autowired JwtTokenProvider jwtTokenProvider;
  @Autowired UserRepository userRepository;
  @Autowired BandMemberRepository bandMemberRepository;

  private Long newUserWithProfile() {
    User user = User.signUp();
    user.updateProfile("합류" + SEQUENCE.incrementAndGet(), null);
    return userRepository.save(user).getId();
  }

  private String bearer(Long userId) {
    return "Bearer " + jwtTokenProvider.createAccessToken(userId);
  }

  // 대표자가 밴드를 만들고 {bandId, inviteCode}를 돌려준다
  private JsonNode createBand(Long leaderId) throws Exception {
    Map<String, Object> body = new LinkedHashMap<>();
    body.put("name", "합류밴드" + SEQUENCE.incrementAndGet());
    body.put("genreCodes", List.of("ROCK"));
    body.put("positionCodes", List.of("VOCAL"));
    body.put("careerLevel", "UNDER_1Y");
    body.put("memberCount", 3);
    body.put("regionCode", "BUSAN");
    body.put("districtCodes", List.of("ALL"));
    body.put("introduction", "합류 테스트 밴드");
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

  private ResultActions join(Long userId, String inviteCode) throws Exception {
    return mockMvc.perform(
        post("/api/v1/bands/join")
            .header(HttpHeaders.AUTHORIZATION, bearer(userId))
            .contentType(MediaType.APPLICATION_JSON)
            .content(JSON.writeValueAsString(Map.of("inviteCode", inviteCode))));
  }

  @Test
  @DisplayName("방 코드로 합류하면(소문자·앞뒤 공백 허용) 팀원으로 들어가고 nextStep이 HOME이 된다")
  void joinsAsMember() throws Exception {
    JsonNode band = createBand(newUserWithProfile());
    long bandId = band.get("bandId").asLong();
    Long userId = newUserWithProfile();

    join(userId, " " + band.get("inviteCode").asText().toLowerCase(Locale.ROOT) + " ")
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.bandId").value(bandId))
        .andExpect(jsonPath("$.data.name").value(band.get("name").asText()));

    BandMember member = bandMemberRepository.findByBandIdAndUserId(bandId, userId).orElseThrow();
    assertThat(member.getRole()).isEqualTo(BandRole.MEMBER);
    assertThat(member.getStatus()).isEqualTo(BandMemberStatus.ACTIVE);
    mockMvc
        .perform(get("/api/v1/users/me").header(HttpHeaders.AUTHORIZATION, bearer(userId)))
        .andExpect(jsonPath("$.data.hasBand").value(true))
        .andExpect(jsonPath("$.data.nextStep").value("HOME"));
  }

  @Test
  @DisplayName("이미 합류한 밴드(대표자 본인 포함)에 다시 합류하면 409 BAND_003")
  void alreadyJoinedIsConflict() throws Exception {
    Long leaderId = newUserWithProfile();
    String code = createBand(leaderId).get("inviteCode").asText();
    Long userId = newUserWithProfile();
    join(userId, code).andExpect(status().isOk());

    join(userId, code)
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.code").value("BAND_003"));
    join(leaderId, code)
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.code").value("BAND_003"));
  }

  @Test
  @DisplayName("없는 방 코드면 404 BAND_002")
  void unknownCodeIsNotFound() throws Exception {
    // 발급하지 않는 문자(0·O·1·I)만 써서 절대 존재하지 않는 코드
    join(newUserWithProfile(), "O0I1")
        .andExpect(status().isNotFound())
        .andExpect(jsonPath("$.code").value("BAND_002"));
  }

  @Test
  @DisplayName("복사해 붙인 탭·줄바꿈이 앞뒤에 있어도 합류한다")
  void acceptsCopiedWhitespace() throws Exception {
    String code = createBand(newUserWithProfile()).get("inviteCode").asText();

    join(newUserWithProfile(), "\t\n" + code + "\n").andExpect(status().isOk());
  }

  @Test
  @DisplayName("나갔던 밴드에 다시 합류하면 같은 행이 팀원(ACTIVE)으로 돌아오고 합류 시각이 바뀐다")
  void rejoinRestoresLeftRow() throws Exception {
    JsonNode band = createBand(newUserWithProfile());
    long bandId = band.get("bandId").asLong();
    String code = band.get("inviteCode").asText();
    Long userId = newUserWithProfile();
    join(userId, code).andExpect(status().isOk());
    // 아직 나가기 API가 없어 DB에서 직접 나간 상태로 만든다
    BandMember member = bandMemberRepository.findByBandIdAndUserId(bandId, userId).orElseThrow();
    LocalDateTime oldJoinedAt = LocalDateTime.of(2020, 1, 1, 0, 0);
    ReflectionTestUtils.setField(member, "status", BandMemberStatus.LEFT);
    ReflectionTestUtils.setField(member, "joinedAt", oldJoinedAt);
    ReflectionTestUtils.setField(member, "leftAt", oldJoinedAt.plusDays(1));
    bandMemberRepository.saveAndFlush(member);

    join(userId, code).andExpect(status().isOk());

    BandMember rejoined = bandMemberRepository.findByBandIdAndUserId(bandId, userId).orElseThrow();
    assertThat(rejoined.getId()).isEqualTo(member.getId());
    assertThat(rejoined.getStatus()).isEqualTo(BandMemberStatus.ACTIVE);
    assertThat(rejoined.getRole()).isEqualTo(BandRole.MEMBER);
    assertThat(rejoined.getJoinedAt()).isAfter(oldJoinedAt);
    assertThat(rejoined.getLeftAt()).isNull();
  }

  @Test
  @DisplayName("없는 회원이면 USER_005")
  void unknownUserIsNotFound() throws Exception {
    String code = createBand(newUserWithProfile()).get("inviteCode").asText();

    join(Long.MAX_VALUE, code)
        .andExpect(status().isNotFound())
        .andExpect(jsonPath("$.code").value("USER_005"));
  }

  @Test
  @DisplayName("방 코드가 비었거나(공백만 포함) 4자리 영문·숫자가 아니면 COMMON_004")
  void invalidFormatIsBadRequest() throws Exception {
    Long userId = newUserWithProfile();
    for (String code : new String[] {"", "   ", "ABC", "ABCDE", "AB-C", "AB CD"}) {
      join(userId, code)
          .andExpect(status().isBadRequest())
          .andExpect(jsonPath("$.code").value("COMMON_004"))
          .andExpect(jsonPath("$.errors[0].field").value("inviteCode"));
    }
  }

  @Test
  @DisplayName("형식은 맞아도 앞뒤 공백까지 20자를 넘으면 길이 제한(@Size)만으로 COMMON_004")
  void tooLongInputIsBadRequest() throws Exception {
    // 공백 20칸 + 코드 4자리 = 24자: 비어 있지 않고 정규식에도 맞아 길이 제한에서만 걸린다
    join(newUserWithProfile(), " ".repeat(20) + "ABCD")
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("COMMON_004"))
        .andExpect(jsonPath("$.errors.length()").value(1))
        .andExpect(jsonPath("$.errors[0].field").value("inviteCode"))
        .andExpect(jsonPath("$.errors[0].reason").value("방 코드는 영문·숫자 4자리여야 합니다."));
  }

  @Test
  @DisplayName("방 코드 필드가 없으면 COMMON_004")
  void missingCodeIsBadRequest() throws Exception {
    mockMvc
        .perform(
            post("/api/v1/bands/join")
                .header(HttpHeaders.AUTHORIZATION, bearer(newUserWithProfile()))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{}"))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("COMMON_004"))
        .andExpect(jsonPath("$.errors[0].field").value("inviteCode"));
  }
}
