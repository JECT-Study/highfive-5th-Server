package com.ject.highfive.band.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;
import static org.hamcrest.Matchers.matchesPattern;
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

// 밴드 생성을 실제 DB(H2)까지 거쳐 확인한다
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
    body.put("districtCodes", List.of("ALL"));
    body.put("introduction", "  주말마다 합주해요 ");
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
    assertThat(band.getCareerLevel()).isEqualTo(CareerLevel.Y1_TO_3);
    assertThat(band.getDeclaredMemberCount()).isEqualTo(4);
    assertThat(band.getRegionCode()).isEqualTo(RegionCode.SEOUL);
    assertThat(band.getCreatedByUserId()).isEqualTo(userId);
    // 소개는 앞뒤 공백을 지워 저장하고, 보내지 않은 사진은 null로 저장한다
    assertThat(band.getIntroduction()).isEqualTo("주말마다 합주해요");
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
  @DisplayName("다른 밴드와 이름이 같아도 만들 수 있다 (결정 #90)")
  void sameNameIsAllowed() throws Exception {
    String name = uniqueName();
    create(newUserWithProfile(), body(name)).andExpect(status().isCreated());

    create(newUserWithProfile(), body(name)).andExpect(status().isCreated());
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
  @DisplayName("이름은 공백 포함 20자까지 되고, 앞뒤 공백은 지워 저장한다")
  void nameAllowsSpacesUpTo20() throws Exception {
    String twenty = "가나다라마바사아자 ABCDEFGHI1";
    assertThat(twenty).hasSize(20);
    create(newUserWithProfile(), body(twenty))
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.data.name").value(twenty));

    MvcResult result =
        create(newUserWithProfile(), body(" 새벽 세시 "))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.data.name").value("새벽 세시"))
            .andReturn();

    long bandId =
        JSON.readTree(result.getResponse().getContentAsString()).at("/data/bandId").asLong();
    assertThat(bandRepository.findById(bandId).orElseThrow().getName()).isEqualTo("새벽 세시");
  }

  @Test
  @DisplayName("이름이 공백만이거나 20자를 넘거나 특수문자·이모지가 있으면 COMMON_004")
  void invalidNameIsBadRequest() throws Exception {
    Long userId = newUserWithProfile();
    String[] names = {
      null, "", "   ", "가".repeat(21), "새벽-세시", "새벽세시!", "밴드😀", "새벽\t세시", "새벽\n세시", "ㅋㅋㅋ"
    };
    for (String name : names) {
      create(userId, body(name))
          .andExpect(status().isBadRequest())
          .andExpect(jsonPath("$.code").value("COMMON_004"))
          .andExpect(jsonPath("$.errors[0].field").value("name"));
    }
  }

  @Test
  @DisplayName("팀원 수는 99명까지 된다 (결정 #42)")
  void memberCountUpTo99() throws Exception {
    Map<String, Object> body = body(uniqueName());
    body.put("memberCount", Band.MEMBER_COUNT_MAX);

    create(newUserWithProfile(), body).andExpect(status().isCreated());
  }

  @Test
  @DisplayName("철회된 연주 기간 5년 이상(OVER_5Y)은 COMMON_004 (결정 #42)")
  void over5YearsCareerLevelIsRejected() throws Exception {
    Map<String, Object> body = body(uniqueName());
    body.put("careerLevel", "OVER_5Y");

    create(newUserWithProfile(), body)
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("COMMON_004"))
        .andExpect(jsonPath("$.errors[0].field").value("careerLevel"));
  }

  @Test
  @DisplayName("대표 사진 주소도 http(s)만 받는다: javascript:·data:는 COMMON_004")
  void profileImageUrlMustBeHttp() throws Exception {
    Long userId = newUserWithProfile();
    for (String url : new String[] {"javascript:alert(1)", "data:image/png;base64,AAAA"}) {
      Map<String, Object> body = body(uniqueName());
      body.put("profileImageUrl", url);
      create(userId, body)
          .andExpect(status().isBadRequest())
          .andExpect(jsonPath("$.errors[0].field").value("profileImageUrl"));
    }
  }

  @Test
  @DisplayName("소개가 없거나 공백만이면 COMMON_004 (결정 #91)")
  void introductionIsRequired() throws Exception {
    Long userId = newUserWithProfile();
    for (String introduction : new String[] {null, "", "   "}) {
      Map<String, Object> body = body(uniqueName());
      body.put("introduction", introduction);

      create(userId, body)
          .andExpect(status().isBadRequest())
          .andExpect(jsonPath("$.code").value("COMMON_004"))
          .andExpect(jsonPath("$.errors[0].field").value("introduction"));
    }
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
    body.put("memberCount", 100);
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
  @DisplayName("시·군·구는 필수이고, 고른 시·도의 코드만, 전체(ALL)는 단독으로만 고를 수 있다 (결정 BE-DEC-94)")
  void validatesDistricts() throws Exception {
    Long userId = newUserWithProfile();
    List<List<String>> invalid =
        List.of(
            List.of(), // 비었음
            List.of("26110"), // 서울이 아닌 부산 중구
            List.of("ALL", "11440"), // 전체 + 구
            List.of("99999")); // 없는 코드
    for (List<String> districts : invalid) {
      Map<String, Object> body = body(uniqueName());
      body.put("districtCodes", districts);
      create(userId, body)
          .andExpect(status().isBadRequest())
          .andExpect(jsonPath("$.code").value("COMMON_004"))
          .andExpect(jsonPath("$.errors[0].field").value("districtCodes"));
    }
    Map<String, Object> missing = body(uniqueName());
    missing.remove("districtCodes");
    create(userId, missing)
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.errors[0].field").value("districtCodes"));

    // 빈 원소는 원소 검증(districtCodes[0]) 한 건만 알리고 시·군·구 규칙 오류를 겹쳐 내지 않는다
    Map<String, Object> blank = body(uniqueName());
    blank.put("districtCodes", List.of(" "));
    create(userId, blank)
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.errors.length()").value(1))
        .andExpect(jsonPath("$.errors[0].field").value("districtCodes[0]"));

    Map<String, Object> sejong = body(uniqueName());
    sejong.put("regionCode", "SEJONG");
    sejong.put("districtCodes", List.of("ALL"));
    create(userId, sejong).andExpect(status().isCreated());
  }

  @Test
  @DisplayName("광주·전남은 전남광주(JEONNAM_GWANGJU) 하나이고 옛 코드는 COMMON_004")
  void mergedJeonnamGwangju() throws Exception {
    Long userId = newUserWithProfile();
    Map<String, Object> merged = body(uniqueName());
    merged.put("regionCode", "JEONNAM_GWANGJU");
    merged.put("districtCodes", List.of("12330", "12110")); // 광산구, 목포시
    create(userId, merged).andExpect(status().isCreated());

    for (String old : List.of("GWANGJU", "JEONNAM")) {
      Map<String, Object> body = body(uniqueName());
      body.put("regionCode", old);
      create(userId, body)
          .andExpect(status().isBadRequest())
          .andExpect(jsonPath("$.errors[0].field").value("regionCode"));
    }
  }

  @Test
  @DisplayName("코드 목록에 활동 지역(시·도 16개)과 연주 기간(3개)이 있다")
  void codesIncludeRegionAndCareerLevel() throws Exception {
    mockMvc
        .perform(
            get("/api/v1/codes")
                .header(HttpHeaders.AUTHORIZATION, bearer(newUserWithProfile()))
                .param("types", "REGION,CAREER_LEVEL"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.REGION.length()").value(16))
        .andExpect(jsonPath("$.data.REGION[0].code").value("SEOUL"))
        .andExpect(
            jsonPath("$.data.REGION[*].code")
                .value(org.hamcrest.Matchers.hasItem("JEONNAM_GWANGJU")))
        .andExpect(
            jsonPath("$.data.CAREER_LEVEL[*].code")
                .value(org.hamcrest.Matchers.contains("UNDER_1Y", "Y1_TO_3", "OVER_3Y")));
  }

  @Test
  @DisplayName("DISTRICT는 region의 시·군·구를 \"OO 전체\"(ALL) 다음에 주고, 세종은 ALL만, region이 없으면 COMMON_004")
  void codesIncludeDistrictsOfRegion() throws Exception {
    String token = bearer(newUserWithProfile());
    mockMvc
        .perform(
            get("/api/v1/codes")
                .header(HttpHeaders.AUTHORIZATION, token)
                .param("types", "DISTRICT")
                .param("region", "SEOUL"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.DISTRICT.length()").value(26))
        .andExpect(jsonPath("$.data.DISTRICT[0].code").value("ALL"))
        .andExpect(jsonPath("$.data.DISTRICT[0].name").value("서울 전체"))
        .andExpect(jsonPath("$.data.DISTRICT[1].code").value("11110"))
        .andExpect(jsonPath("$.data.DISTRICT[1].name").value("종로구"));
    mockMvc
        .perform(
            get("/api/v1/codes")
                .header(HttpHeaders.AUTHORIZATION, token)
                .param("types", "DISTRICT")
                .param("region", "SEJONG"))
        .andExpect(
            jsonPath("$.data.DISTRICT[*].code").value(org.hamcrest.Matchers.contains("ALL")));
    mockMvc
        .perform(
            get("/api/v1/codes")
                .header(HttpHeaders.AUTHORIZATION, token)
                .param("types", "DISTRICT"))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("COMMON_004"))
        .andExpect(jsonPath("$.errors[0].field").value("region"));
    mockMvc
        .perform(
            get("/api/v1/codes")
                .header(HttpHeaders.AUTHORIZATION, token)
                .param("types", "DISTRICT")
                .param("region", ""))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.errors[0].field").value("region"));
    mockMvc
        .perform(
            get("/api/v1/codes")
                .header(HttpHeaders.AUTHORIZATION, token)
                .param("types", "DISTRICT")
                .param("region", "GWANGJU"))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("COMMON_004"))
        .andExpect(jsonPath("$.errors[0].field").value("region"));
  }
}
