package com.ject.highfive.band.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;
import static org.hamcrest.Matchers.matchesPattern;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.ject.highfive.band.entity.Band;
import com.ject.highfive.band.entity.BandGenre;
import com.ject.highfive.band.entity.BandMember;
import com.ject.highfive.band.entity.BandPosition;
import com.ject.highfive.band.entity.BandRole;
import com.ject.highfive.band.entity.BandStatus;
import com.ject.highfive.band.repository.BandGenreRepository;
import com.ject.highfive.band.repository.BandMemberRepository;
import com.ject.highfive.band.repository.BandPositionRepository;
import com.ject.highfive.band.repository.BandRepository;
import com.ject.highfive.code.entity.CareerLevel;
import com.ject.highfive.code.entity.GenreCode;
import com.ject.highfive.code.entity.PositionCode;
import com.ject.highfive.code.entity.RegionCode;
import com.ject.highfive.global.security.jwt.JwtTokenProvider;
import com.ject.highfive.user.entity.User;
import com.ject.highfive.user.repository.UserRepository;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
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
import tools.jackson.databind.json.JsonMapper;

// 밴드 생성·이름 확인을 실제 DB(H2)까지 거쳐 확인한다. 테스트끼리 DB를 공유하므로 이름은 테스트마다 다르게 만든다
@SpringBootTest
@AutoConfigureMockMvc
class BandApiTest {

  private static final AtomicInteger SEQUENCE = new AtomicInteger();
  private static final JsonMapper JSON = JsonMapper.builder().build();

  @Autowired MockMvc mockMvc;
  @Autowired JwtTokenProvider jwtTokenProvider;
  @Autowired UserRepository userRepository;
  @Autowired BandRepository bandRepository;
  @Autowired BandMemberRepository bandMemberRepository;
  @Autowired BandGenreRepository bandGenreRepository;
  @Autowired BandPositionRepository bandPositionRepository;

  private static String uniqueName() {
    return "밴드" + SEQUENCE.incrementAndGet();
  }

  // 닉네임까지 저장한 회원 (테스트 DB에는 약관이 없어 nextStep이 밴드 단계부터 시작한다)
  private Long newUserWithProfile() {
    User user = User.signUp();
    user.updateProfile("밴드장" + SEQUENCE.incrementAndGet(), null);
    return userRepository.save(user).getId();
  }

  private String bearer(Long userId) {
    return "Bearer " + jwtTokenProvider.createAccessToken(userId);
  }

  private static Map<String, Object> body(String name) {
    Map<String, Object> body = new LinkedHashMap<>();
    body.put("name", name);
    body.put("genreCodes", List.of("ROCK", "ETC", "ROCK"));
    body.put("genreCustomName", " 시티팝 ");
    body.put("positionCodes", List.of("VOCAL", "DRUM"));
    body.put("positionCustomName", null);
    body.put("careerLevel", "Y1_TO_3");
    body.put("memberCount", 4);
    body.put("regionCode", "SEOUL");
    body.put("introduction", "  ");
    body.put("profileImageUrl", null);
    return body;
  }

  private ResultActions create(Long userId, Map<String, Object> body) throws Exception {
    return mockMvc.perform(
        post("/api/v1/bands")
            .header(HttpHeaders.AUTHORIZATION, bearer(userId))
            .contentType(MediaType.APPLICATION_JSON)
            .content(JSON.writeValueAsString(body)));
  }

  private ResultActions checkName(Long userId, String name) throws Exception {
    return mockMvc.perform(
        get("/api/v1/bands/name-availability")
            .header(HttpHeaders.AUTHORIZATION, bearer(userId))
            .param("name", name));
  }

  @Test
  @DisplayName("밴드를 만들면 201과 방 코드를 주고, 만든 회원이 대표자로 들어가며 nextStep이 HOME이 된다")
  void createsBandWithLeader() throws Exception {
    Long userId = newUserWithProfile();
    String name = uniqueName();
    mockMvc
        .perform(get("/api/v1/users/me").header(HttpHeaders.AUTHORIZATION, bearer(userId)))
        .andExpect(jsonPath("$.data.hasBand").value(false))
        .andExpect(jsonPath("$.data.nextStep").value("BAND_START"));

    MvcResult result =
        create(userId, body(name))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.status").value(201))
            .andExpect(jsonPath("$.data.name").value(name))
            .andExpect(jsonPath("$.data.inviteCode").value(matchesPattern("^[A-HJ-NP-Z2-9]{4}$")))
            .andReturn();
    long bandId =
        JSON.readTree(result.getResponse().getContentAsString()).at("/data/bandId").asLong();

    Band band = bandRepository.findById(bandId).orElseThrow();
    assertThat(band.getStatus()).isEqualTo(BandStatus.ACTIVE);
    assertThat(band.getActiveName()).isEqualTo(name);
    assertThat(band.getCareerLevel()).isEqualTo(CareerLevel.Y1_TO_3);
    assertThat(band.getDeclaredMemberCount()).isEqualTo(4);
    assertThat(band.getRegionCode()).isEqualTo(RegionCode.SEOUL);
    assertThat(band.getCreatedByUserId()).isEqualTo(userId);
    // 공백만 보낸 소개·보내지 않은 사진은 null로 저장한다
    assertThat(band.getIntroduction()).isNull();
    assertThat(band.getProfileImageUrl()).isNull();

    assertThat(bandMemberRepository.findAll())
        .filteredOn(member -> member.getBand().getId() == bandId)
        .extracting(member -> member.getUser().getId(), BandMember::getRole)
        .containsExactly(tuple(userId, BandRole.LEADER));
    assertThat(bandGenreRepository.findAllByBandIdOrderByIdAsc(bandId))
        .extracting(BandGenre::getGenreCode, BandGenre::getCustomName)
        .containsExactly(tuple(GenreCode.ROCK, null), tuple(GenreCode.ETC, "시티팝"));
    assertThat(bandPositionRepository.findAllByBandIdOrderByIdAsc(bandId))
        .extracting(BandPosition::getPositionCode)
        .containsExactly(PositionCode.VOCAL, PositionCode.DRUM);
    mockMvc
        .perform(get("/api/v1/users/me").header(HttpHeaders.AUTHORIZATION, bearer(userId)))
        .andExpect(jsonPath("$.data.hasBand").value(true))
        .andExpect(jsonPath("$.data.nextStep").value("HOME"));
  }

  @Test
  @DisplayName("살아 있는 밴드와 같은 이름이면 409 BAND_001")
  void duplicateNameIsConflict() throws Exception {
    String name = uniqueName();
    create(newUserWithProfile(), body(name)).andExpect(status().isCreated());

    create(newUserWithProfile(), body(name))
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.code").value("BAND_001"));
  }

  @Test
  @DisplayName("한 회원이 여러 밴드를 만들 수 있고 각각 대표자가 된다")
  void oneUserCanCreateManyBands() throws Exception {
    Long userId = newUserWithProfile();

    create(userId, body(uniqueName())).andExpect(status().isCreated());
    create(userId, body(uniqueName())).andExpect(status().isCreated());

    assertThat(bandMemberRepository.findAll())
        .filteredOn(member -> member.getUser().getId().equals(userId))
        .extracting(BandMember::getRole)
        .containsExactly(BandRole.LEADER, BandRole.LEADER);
  }

  @Test
  @DisplayName("이름 확인: 사용 가능(1자 포함), 이미 있음, 길이·문자 오류를 200 + 사유로 알려 준다")
  void nameAvailability() throws Exception {
    Long userId = newUserWithProfile();
    String taken = uniqueName();
    create(userId, body(taken)).andExpect(status().isCreated());

    checkName(userId, uniqueName())
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.available").value(true))
        .andExpect(jsonPath("$.data.reason").value(nullValue()));
    checkName(userId, "갈").andExpect(jsonPath("$.data.available").value(true));
    checkName(userId, taken).andExpect(jsonPath("$.data.reason").value("DUPLICATED"));
    checkName(userId, "열한글자짜리밴드이름임").andExpect(jsonPath("$.data.reason").value("INVALID_LENGTH"));
    checkName(userId, "").andExpect(jsonPath("$.data.reason").value("INVALID_LENGTH"));
    checkName(userId, "   ").andExpect(jsonPath("$.data.reason").value("INVALID_LENGTH"));
    checkName(userId, "새벽 세시").andExpect(jsonPath("$.data.reason").value("INVALID_CHARACTER"));
  }

  @Test
  @DisplayName("이름 확인에 name 파라미터가 없으면 COMMON_004")
  void nameAvailabilityRequiresName() throws Exception {
    mockMvc
        .perform(
            get("/api/v1/bands/name-availability")
                .header(HttpHeaders.AUTHORIZATION, bearer(newUserWithProfile())))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("COMMON_004"));
  }

  @Test
  @DisplayName("팀원 수 0, 소개 200자 초과, 직접입력(CUSTOM) 포지션의 값 누락은 COMMON_004")
  void validatesBoundaries() throws Exception {
    Map<String, Object> body = body(uniqueName());
    body.put("memberCount", 0);
    body.put("introduction", "가".repeat(201));
    body.put("positionCodes", List.of("VOCAL", "CUSTOM"));

    create(newUserWithProfile(), body)
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("COMMON_004"))
        .andExpect(
            jsonPath("$.errors[*].field")
                .value(
                    org.hamcrest.Matchers.containsInAnyOrder(
                        "memberCount", "introduction", "positionCustomName")));
  }

  @Test
  @DisplayName("팀원 수 범위·없는 지역 코드·기타 장르의 직접 입력 누락은 COMMON_004 + 필드별 사유")
  void validatesFields() throws Exception {
    Map<String, Object> body = body(uniqueName());
    body.put("memberCount", 21);
    body.put("regionCode", "MARS");
    body.put("genreCustomName", null);

    create(newUserWithProfile(), body)
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("COMMON_004"))
        .andExpect(
            jsonPath("$.errors[*].field")
                .value(
                    org.hamcrest.Matchers.containsInAnyOrder(
                        "memberCount", "regionCode", "genreCustomName")));
  }

  @Test
  @DisplayName("코드 목록에 활동 지역(시·도 17개)과 연주 기간(3개)이 있다")
  void codesIncludeRegionAndCareerLevel() throws Exception {
    mockMvc
        .perform(
            get("/api/v1/codes")
                .header(HttpHeaders.AUTHORIZATION, bearer(newUserWithProfile()))
                .param("types", "REGION,CAREER_LEVEL"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.REGION.length()").value(17))
        .andExpect(jsonPath("$.data.REGION[0].code").value("SEOUL"))
        .andExpect(
            jsonPath("$.data.CAREER_LEVEL[*].code")
                .value(org.hamcrest.Matchers.contains("UNDER_1Y", "Y1_TO_3", "OVER_3Y")));
  }
}
