package com.ject.highfive.band.controller;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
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
import java.util.ArrayList;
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

// 밴드 프로필 수정을 실제 DB(H2)까지 거쳐 확인한다. 밴드는 생성·합류 API로 만든다
@SpringBootTest
@AutoConfigureMockMvc
class BandProfileUpdateApiTest {

  private static final AtomicInteger SEQUENCE = new AtomicInteger();
  private static final JsonMapper JSON = JsonMapper.builder().build();

  @Autowired MockMvc mockMvc;
  @Autowired JwtTokenProvider jwtTokenProvider;
  @Autowired UserRepository userRepository;
  @Autowired BandRepository bandRepository;
  @Autowired BandMemberRepository bandMemberRepository;

  private Long newUser() {
    User user = User.signUp();
    // 닉네임은 UNIQUE이고 테스트끼리 H2 DB를 공유하므로 다른 테스트 클래스와 겹치지 않는 접두어를 쓴다
    user.updateProfile("밴드수정" + SEQUENCE.incrementAndGet(), null);
    return userRepository.save(user).getId();
  }

  private String bearer(Long userId) {
    return "Bearer " + jwtTokenProvider.createAccessToken(userId);
  }

  private JsonNode createBand(Long leaderId) throws Exception {
    Map<String, Object> body = new LinkedHashMap<>();
    body.put("name", "수정 전 밴드");
    body.put("genreCodes", List.of("ROCK", "ETC"));
    body.put("genreCustomName", "시티팝");
    body.put("positionCodes", List.of("VOCAL"));
    body.put("careerLevel", "UNDER_1Y");
    body.put("regionCode", "BUSAN");
    body.put("districtCodes", List.of("ALL"));
    body.put("introduction", "수정 전 소개");
    body.put("profileImageUrl", "https://cdn.example.com/old.jpg");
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

  private void join(Long userId, String inviteCode) throws Exception {
    mockMvc
        .perform(
            post("/api/v1/bands/join")
                .header(HttpHeaders.AUTHORIZATION, bearer(userId))
                .contentType(MediaType.APPLICATION_JSON)
                .content(JSON.writeValueAsString(Map.of("inviteCode", inviteCode))))
        .andExpect(status().isOk());
  }

  // 수정 요청 기본값: 모든 항목을 바꾼다
  private static Map<String, Object> body() {
    Map<String, Object> body = new LinkedHashMap<>();
    body.put("name", "  수정 후 밴드 ");
    body.put("genreCodes", List.of("POP", "JAZZ"));
    body.put("genreCustomName", null);
    body.put("positionCodes", List.of("DRUM", "CUSTOM"));
    body.put("positionCustomName", " 하모니카 ");
    body.put("careerLevel", "OVER_3Y");
    body.put("regionCode", "SEOUL");
    body.put("districtCodes", List.of("11680"));
    body.put("introduction", " 수정 후 소개 ");
    body.put("profileImageUrl", null);
    body.put("snsLinks", List.of("https://instagram.com/b", "http://youtube.com/@b"));
    body.put("photos", List.of("https://cdn.example.com/p0.jpg", "https://cdn.example.com/p1.jpg"));
    body.put("videos", List.of("https://youtu.be/v0"));
    return body;
  }

  private ResultActions update(Long userId, Object bandId, Map<String, Object> body)
      throws Exception {
    return mockMvc.perform(
        put("/api/v1/bands/" + bandId)
            .header(HttpHeaders.AUTHORIZATION, bearer(userId))
            .contentType(MediaType.APPLICATION_JSON)
            .content(JSON.writeValueAsString(body)));
  }

  @Test
  @DisplayName("대표자가 아닌 팀원도 모든 항목을 바꿀 수 있고, 응답과 조회에 그대로 나온다 (방 코드는 그대로)")
  void memberUpdatesEverything() throws Exception {
    JsonNode created = createBand(newUser());
    long bandId = created.get("bandId").asLong();
    Long member = newUser();
    join(member, created.get("inviteCode").asText());

    update(member, bandId, body())
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.name").value("수정 후 밴드"))
        .andExpect(jsonPath("$.data.genreCodes").value(Matchers.contains("POP", "JAZZ")))
        .andExpect(jsonPath("$.data.genreCustomName").value(Matchers.nullValue()))
        .andExpect(jsonPath("$.data.positionCodes").value(Matchers.contains("DRUM", "CUSTOM")))
        .andExpect(jsonPath("$.data.positionCustomName").value("하모니카"))
        .andExpect(jsonPath("$.data.careerLevel").value("OVER_3Y"))
        .andExpect(jsonPath("$.data.memberCount").value(2))
        .andExpect(jsonPath("$.data.regionCode").value("SEOUL"))
        .andExpect(jsonPath("$.data.districtCodes").value(Matchers.contains("11680")))
        .andExpect(jsonPath("$.data.introduction").value("수정 후 소개"))
        .andExpect(jsonPath("$.data.profileImageUrl").value(Matchers.nullValue()))
        .andExpect(
            jsonPath("$.data.snsLinks")
                .value(Matchers.contains("https://instagram.com/b", "http://youtube.com/@b")))
        .andExpect(
            jsonPath("$.data.photos")
                .value(
                    Matchers.contains(
                        "https://cdn.example.com/p0.jpg", "https://cdn.example.com/p1.jpg")))
        .andExpect(jsonPath("$.data.videos").value(Matchers.contains("https://youtu.be/v0")))
        .andExpect(jsonPath("$.data.myRole").value("MEMBER"))
        .andExpect(jsonPath("$.data.inviteCode").value(created.get("inviteCode").asText()));

    mockMvc
        .perform(get("/api/v1/bands/" + bandId).header(HttpHeaders.AUTHORIZATION, bearer(member)))
        .andExpect(jsonPath("$.data.name").value("수정 후 밴드"))
        .andExpect(jsonPath("$.data.photos.length()").value(2));
  }

  @Test
  @DisplayName("예전 앱이 보내는 memberCount는 무시하고, 응답은 지금 합류한 팀원 수다")
  void memberCountIsIgnored() throws Exception {
    Long leader = newUser();
    long bandId = createBand(leader).get("bandId").asLong();
    Map<String, Object> body = body();
    body.put("memberCount", 99);

    update(leader, bandId, body)
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.memberCount").value(1));
  }

  @Test
  @DisplayName("같은 장르·순서로 다시 저장해도 UNIQUE에 걸리지 않고, 목록을 비우거나 빼면 모두 지운다")
  void resaveSameValuesAndClearLists() throws Exception {
    Long leader = newUser();
    long bandId = createBand(leader).get("bandId").asLong();
    update(leader, bandId, body()).andExpect(status().isOk());

    // 같은 값으로 한 번 더: 지우고 다시 저장하는 순서가 틀리면 UNIQUE 위반(500)이 난다
    update(leader, bandId, body())
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.snsLinks.length()").value(2));

    Map<String, Object> cleared = body();
    cleared.put("snsLinks", List.of());
    cleared.put("photos", null);
    cleared.remove("videos");
    update(leader, bandId, cleared)
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.snsLinks.length()").value(0))
        .andExpect(jsonPath("$.data.photos.length()").value(0))
        .andExpect(jsonPath("$.data.videos.length()").value(0));
  }

  @Test
  @DisplayName("팀원이 아니거나 나간 팀원이면 403 AUTH_005, 없는·삭제된 밴드는 404 BAND_004")
  void forbiddenAndNotFound() throws Exception {
    JsonNode created = createBand(newUser());
    long bandId = created.get("bandId").asLong();
    Long left = newUser();
    join(left, created.get("inviteCode").asText());
    BandMember membership = bandMemberRepository.findByBandIdAndUserId(bandId, left).orElseThrow();
    ReflectionTestUtils.setField(membership, "status", BandMemberStatus.LEFT);
    bandMemberRepository.saveAndFlush(membership);

    update(newUser(), bandId, body())
        .andExpect(status().isForbidden())
        .andExpect(jsonPath("$.code").value("AUTH_005"));
    update(left, bandId, body())
        .andExpect(status().isForbidden())
        .andExpect(jsonPath("$.code").value("AUTH_005"));
    update(left, Long.MAX_VALUE, body())
        .andExpect(status().isNotFound())
        .andExpect(jsonPath("$.code").value("BAND_004"));

    Long leader = newUser();
    long deletedId = createBand(leader).get("bandId").asLong();
    Band deleted = bandRepository.findById(deletedId).orElseThrow();
    ReflectionTestUtils.setField(deleted, "status", BandStatus.DELETED);
    bandRepository.saveAndFlush(deleted);
    update(leader, deletedId, body())
        .andExpect(status().isNotFound())
        .andExpect(jsonPath("$.code").value("BAND_004"));
  }

  @Test
  @DisplayName("SNS 4개·사진 11장·영상 6개, http(s)가 아닌 링크, 공백이 든 링크는 COMMON_004")
  void validatesLinks() throws Exception {
    Long leader = newUser();
    Map<String, Object> tooMany = body();
    tooMany.put("snsLinks", links(4));
    tooMany.put("photos", links(11));
    tooMany.put("videos", links(6));
    long bandId = createBand(leader).get("bandId").asLong();
    update(leader, bandId, tooMany)
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("COMMON_004"))
        .andExpect(
            jsonPath("$.errors[*].field")
                .value(Matchers.containsInAnyOrder("snsLinks", "photos", "videos")));

    Map<String, Object> badScheme = body();
    badScheme.put("snsLinks", List.of("javascript:alert(1)"));
    badScheme.put("photos", List.of("ftp://cdn.example.com/p.jpg"));
    badScheme.put("videos", List.of("https://youtu.be/a b"));
    update(leader, bandId, badScheme)
        .andExpect(status().isBadRequest())
        .andExpect(
            jsonPath("$.errors[*].field")
                .value(Matchers.containsInAnyOrder("snsLinks[0]", "photos[0]", "videos[0]")));
  }

  @Test
  @DisplayName("기본 정보 검증은 밴드 생성과 같다: 이름 공백만·소개 누락·기타 장르 값 누락은 COMMON_004")
  void validatesBasicFieldsLikeCreate() throws Exception {
    Long leader = newUser();
    Map<String, Object> invalid = body();
    invalid.put("name", "   ");
    invalid.put("introduction", null);
    invalid.put("genreCodes", List.of("ETC"));
    long bandId = createBand(leader).get("bandId").asLong();

    update(leader, bandId, invalid)
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("COMMON_004"))
        .andExpect(
            jsonPath("$.errors[*].field")
                .value(Matchers.hasItems("name", "introduction", "genreCustomName")));
  }

  @Test
  @DisplayName("상한 개수(SNS 3·사진 10·영상 5)와 500자 링크는 통과하고, 501자는 COMMON_004")
  void acceptsUpperBounds() throws Exception {
    String link500 = "https://example.com/" + "a".repeat(480);
    Map<String, Object> full = body();
    full.put("snsLinks", List.of(link500, "https://a.example", "https://b.example"));
    full.put("photos", links(10));
    full.put("videos", links(5));
    Map<String, Object> tooLong = body();
    tooLong.put("snsLinks", List.of(link500 + "a"));
    Long leader = newUser();
    long bandId = createBand(leader).get("bandId").asLong();

    update(leader, bandId, full)
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.snsLinks.length()").value(3))
        .andExpect(jsonPath("$.data.snsLinks[0]").value(link500))
        .andExpect(jsonPath("$.data.photos.length()").value(10))
        .andExpect(jsonPath("$.data.videos.length()").value(5));
    update(leader, bandId, tooLong)
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.errors[0].field").value("snsLinks[0]"));
  }

  @Test
  @DisplayName("목록 안의 null·빈 값, 호스트 없는 주소, 유니코드 공백·제어문자가 든 링크는 COMMON_004")
  void rejectsBlankElementsAndMalformedHosts() throws Exception {
    Long leader = newUser();
    long bandId = createBand(leader).get("bandId").asLong();
    String[] malformed = {
      "https:///path",
      "https://?a=1",
      "https://#frag",
      "https://example.com nb",
      "https://example.com　x",
      "https://example.com\u0000"
    };
    for (String link : malformed) {
      Map<String, Object> bad = body();
      bad.put("videos", List.of(link));
      update(leader, bandId, bad)
          .andExpect(status().isBadRequest())
          .andExpect(jsonPath("$.errors[0].field").value("videos[0]"));
    }
    Map<String, Object> blanks = body();
    blanks.put("snsLinks", java.util.Arrays.asList((String) null));
    blanks.put("photos", List.of("  "));
    update(leader, bandId, blanks)
        .andExpect(status().isBadRequest())
        .andExpect(
            jsonPath("$.errors[*].field").value(Matchers.hasItems("snsLinks[0]", "photos[0]")));
  }

  @Test
  @DisplayName("대표 사진도 http(s)만: javascript:·data:·공백이 든 주소는 COMMON_004, 빈 문자열은 지운 것으로 본다")
  void profileImageUrlMustBeHttp() throws Exception {
    Long leader = newUser();
    long bandId = createBand(leader).get("bandId").asLong();
    String[] unsafe = {
      "javascript:alert(1)",
      "data:image/svg+xml,<svg onload=alert(1)>",
      "  https://cdn.example.com/a.jpg  ",
      "not-a-url"
    };
    for (String url : unsafe) {
      Map<String, Object> bad = body();
      bad.put("profileImageUrl", url);
      update(leader, bandId, bad)
          .andExpect(status().isBadRequest())
          .andExpect(jsonPath("$.errors[0].field").value("profileImageUrl"));
    }
    Map<String, Object> empty = body();
    empty.put("profileImageUrl", "");
    update(leader, bandId, empty)
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.profileImageUrl").value(Matchers.nullValue()));
  }

  @Test
  @DisplayName("토큰이 없으면 401 AUTH_001, bandId가 숫자가 아니면 400 COMMON_004")
  void unauthenticatedAndInvalidId() throws Exception {
    mockMvc
        .perform(
            put("/api/v1/bands/1")
                .contentType(MediaType.APPLICATION_JSON)
                .content(JSON.writeValueAsString(body())))
        .andExpect(status().isUnauthorized())
        .andExpect(jsonPath("$.code").value("AUTH_001"));
    update(newUser(), "abc", body())
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("COMMON_004"));
  }

  private static List<String> links(int count) {
    List<String> links = new ArrayList<>();
    for (int i = 0; i < count; i++) {
      links.add("https://example.com/" + i);
    }
    return links;
  }
}
