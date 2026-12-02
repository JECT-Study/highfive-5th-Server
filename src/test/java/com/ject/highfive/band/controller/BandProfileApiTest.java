package com.ject.highfive.band.controller;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.ject.highfive.band.entity.Band;
import com.ject.highfive.band.entity.BandMedia;
import com.ject.highfive.band.entity.BandMediaType;
import com.ject.highfive.band.entity.BandMember;
import com.ject.highfive.band.entity.BandMemberStatus;
import com.ject.highfive.band.entity.BandRole;
import com.ject.highfive.band.entity.BandSnsLink;
import com.ject.highfive.band.entity.BandStatus;
import com.ject.highfive.band.repository.BandMediaRepository;
import com.ject.highfive.band.repository.BandMemberRepository;
import com.ject.highfive.band.repository.BandRepository;
import com.ject.highfive.band.repository.BandSnsLinkRepository;
import com.ject.highfive.code.entity.PositionCode;
import com.ject.highfive.global.security.jwt.JwtTokenProvider;
import com.ject.highfive.user.entity.User;
import com.ject.highfive.user.entity.UserPosition;
import com.ject.highfive.user.repository.UserPositionRepository;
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

// 밴드 프로필 조회를 실제 DB(H2)까지 거쳐 확인한다. 밴드는 생성·합류 API로 만든다
@SpringBootTest
@AutoConfigureMockMvc
class BandProfileApiTest {

  private static final AtomicInteger SEQUENCE = new AtomicInteger();
  private static final JsonMapper JSON = JsonMapper.builder().build();

  @Autowired MockMvc mockMvc;
  @Autowired JwtTokenProvider jwtTokenProvider;
  @Autowired UserRepository userRepository;
  @Autowired UserPositionRepository userPositionRepository;
  @Autowired BandRepository bandRepository;
  @Autowired BandMemberRepository bandMemberRepository;
  @Autowired BandSnsLinkRepository bandSnsLinkRepository;
  @Autowired BandMediaRepository bandMediaRepository;

  // 닉네임과 개인 프로필 포지션이 있는 회원
  private User newUser(String nickname, PositionCode... positions) {
    User user = User.signUp();
    user.updateProfile(nickname + SEQUENCE.incrementAndGet(), null);
    User saved = userRepository.save(user);
    for (PositionCode position : positions) {
      userPositionRepository.save(
          new UserPosition(saved, position, position == PositionCode.CUSTOM ? "하모니카" : null));
    }
    return saved;
  }

  private String bearer(Long userId) {
    return "Bearer " + jwtTokenProvider.createAccessToken(userId);
  }

  private JsonNode createBand(Long leaderId) throws Exception {
    Map<String, Object> body = new LinkedHashMap<>();
    body.put("name", "프로필 밴드 " + SEQUENCE.incrementAndGet());
    body.put("genreCodes", List.of("ROCK", "ETC"));
    body.put("genreCustomName", "시티팝");
    body.put("positionCodes", List.of("VOCAL", "DRUM"));
    body.put("careerLevel", "OVER_3Y");
    body.put("memberCount", 5);
    body.put("regionCode", "SEOUL");
    body.put("districtCodes", List.of("11440", "11410", "11440"));
    body.put("introduction", "프로필 테스트 밴드");
    body.put("profileImageUrl", "https://cdn.example.com/bands/p.jpg");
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

  private ResultActions profile(Long viewerId, Object bandId) throws Exception {
    return mockMvc.perform(
        get("/api/v1/bands/" + bandId).header(HttpHeaders.AUTHORIZATION, bearer(viewerId)));
  }

  @Test
  @DisplayName("팀원이 보면 밴드 정보·SNS·사진·영상·팀원(대표자 먼저, 개인 포지션)과 내 역할·방 코드를 준다")
  void memberSeesFullProfile() throws Exception {
    User leader = newUser("대표", PositionCode.GUITAR);
    User member = newUser("팀원", PositionCode.VOCAL, PositionCode.CUSTOM);
    JsonNode created = createBand(leader.getId());
    long bandId = created.get("bandId").asLong();
    join(member.getId(), created.get("inviteCode").asText());
    Band band = bandRepository.findById(bandId).orElseThrow();
    bandSnsLinkRepository.save(new BandSnsLink(band, "https://instagram.com/b", 1));
    bandSnsLinkRepository.save(new BandSnsLink(band, "https://youtube.com/@b", 0));
    bandMediaRepository.save(new BandMedia(band, BandMediaType.VIDEO, "https://youtu.be/v", 0));
    bandMediaRepository.save(new BandMedia(band, BandMediaType.PHOTO, "https://cdn/p2.jpg", 1));
    bandMediaRepository.save(new BandMedia(band, BandMediaType.PHOTO, "https://cdn/p1.jpg", 0));

    profile(member.getId(), bandId)
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.bandId").value(bandId))
        .andExpect(jsonPath("$.data.name").value(created.get("name").asText()))
        .andExpect(jsonPath("$.data.genreCodes").value(Matchers.contains("ROCK", "ETC")))
        .andExpect(jsonPath("$.data.genreCustomName").value("시티팝"))
        .andExpect(jsonPath("$.data.positionCodes").value(Matchers.contains("VOCAL", "DRUM")))
        .andExpect(jsonPath("$.data.positionCustomName").value(Matchers.nullValue()))
        .andExpect(jsonPath("$.data.careerLevel").value("OVER_3Y"))
        .andExpect(jsonPath("$.data.memberCount").value(5))
        .andExpect(jsonPath("$.data.regionCode").value("SEOUL"))
        .andExpect(jsonPath("$.data.districtCodes").value(Matchers.contains("11440", "11410")))
        .andExpect(jsonPath("$.data.introduction").value("프로필 테스트 밴드"))
        .andExpect(jsonPath("$.data.profileImageUrl").value("https://cdn.example.com/bands/p.jpg"))
        .andExpect(
            jsonPath("$.data.snsLinks")
                .value(Matchers.contains("https://youtube.com/@b", "https://instagram.com/b")))
        .andExpect(
            jsonPath("$.data.photos")
                .value(Matchers.contains("https://cdn/p1.jpg", "https://cdn/p2.jpg")))
        .andExpect(jsonPath("$.data.videos").value(Matchers.contains("https://youtu.be/v")))
        .andExpect(jsonPath("$.data.members.length()").value(2))
        .andExpect(jsonPath("$.data.members[0].userId").value(leader.getId()))
        .andExpect(jsonPath("$.data.members[0].nickname").value(leader.getNickname()))
        .andExpect(jsonPath("$.data.members[0].role").value("LEADER"))
        .andExpect(jsonPath("$.data.members[0].positionCodes").value(Matchers.contains("GUITAR")))
        .andExpect(jsonPath("$.data.members[1].userId").value(member.getId()))
        .andExpect(jsonPath("$.data.members[1].role").value("MEMBER"))
        .andExpect(
            jsonPath("$.data.members[1].positionCodes").value(Matchers.contains("VOCAL", "CUSTOM")))
        .andExpect(jsonPath("$.data.members[1].positionCustomName").value("하모니카"))
        .andExpect(jsonPath("$.data.isMyBand").value(true))
        .andExpect(jsonPath("$.data.myRole").value("MEMBER"))
        .andExpect(jsonPath("$.data.inviteCode").value(created.get("inviteCode").asText()));
  }

  @Test
  @DisplayName("다른 회원이 보면 isMyBand=false, 내 역할·방 코드는 null, 목록 값이 없으면 빈 배열")
  void outsiderSeesProfileWithoutInviteCode() throws Exception {
    JsonNode created = createBand(newUser("대표").getId());

    profile(newUser("구경").getId(), created.get("bandId").asLong())
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.isMyBand").value(false))
        .andExpect(jsonPath("$.data.myRole").value(Matchers.nullValue()))
        .andExpect(jsonPath("$.data.inviteCode").value(Matchers.nullValue()))
        .andExpect(jsonPath("$.data.snsLinks.length()").value(0))
        .andExpect(jsonPath("$.data.photos.length()").value(0))
        .andExpect(jsonPath("$.data.videos.length()").value(0))
        .andExpect(jsonPath("$.data.members.length()").value(1))
        .andExpect(jsonPath("$.data.members[0].positionCodes.length()").value(0));
  }

  @Test
  @DisplayName("대표자가 나중에 합류한 회원이어도(위임 뒤) 대표자를 먼저 보여 주고, 팀원 프로필 사진을 준다")
  void leaderComesFirstEvenIfJoinedLater() throws Exception {
    User founder = newUser("창단");
    JsonNode created = createBand(founder.getId());
    User newLeader = newUser("새대표");
    newLeader.updateProfile(newLeader.getNickname(), "https://cdn.example.com/users/leader.jpg");
    userRepository.save(newLeader);
    join(newLeader.getId(), created.get("inviteCode").asText());
    // 아직 위임 API가 없어 DB에서 직접 역할을 바꾼다: 먼저 합류한 창단자는 팀원, 나중에 합류한 회원이 대표자
    long bandId = created.get("bandId").asLong();
    BandMember founderMembership =
        bandMemberRepository.findByBandIdAndUserId(bandId, founder.getId()).orElseThrow();
    ReflectionTestUtils.setField(founderMembership, "role", BandRole.MEMBER);
    bandMemberRepository.saveAndFlush(founderMembership);
    BandMember leaderMembership =
        bandMemberRepository.findByBandIdAndUserId(bandId, newLeader.getId()).orElseThrow();
    ReflectionTestUtils.setField(leaderMembership, "role", BandRole.LEADER);
    bandMemberRepository.saveAndFlush(leaderMembership);

    profile(founder.getId(), bandId)
        .andExpect(jsonPath("$.data.members.length()").value(2))
        .andExpect(jsonPath("$.data.members[0].userId").value(newLeader.getId()))
        .andExpect(jsonPath("$.data.members[0].role").value("LEADER"))
        .andExpect(
            jsonPath("$.data.members[0].profileImageUrl")
                .value("https://cdn.example.com/users/leader.jpg"))
        .andExpect(jsonPath("$.data.members[1].userId").value(founder.getId()))
        .andExpect(jsonPath("$.data.members[1].profileImageUrl").value(Matchers.nullValue()))
        .andExpect(jsonPath("$.data.myRole").value("MEMBER"));
  }

  @Test
  @DisplayName("나간 팀원은 목록에서 빠지고, 그 회원이 보면 내 밴드가 아니다")
  void leftMemberIsExcluded() throws Exception {
    JsonNode created = createBand(newUser("대표").getId());
    long bandId = created.get("bandId").asLong();
    User left = newUser("나감");
    join(left.getId(), created.get("inviteCode").asText());
    // 아직 내보내기 API가 없어 DB에서 직접 나간 상태로 만든다
    BandMember membership =
        bandMemberRepository.findByBandIdAndUserId(bandId, left.getId()).orElseThrow();
    ReflectionTestUtils.setField(membership, "status", BandMemberStatus.LEFT);
    bandMemberRepository.saveAndFlush(membership);

    profile(left.getId(), bandId)
        .andExpect(jsonPath("$.data.members.length()").value(1))
        .andExpect(jsonPath("$.data.isMyBand").value(false))
        .andExpect(jsonPath("$.data.inviteCode").value(Matchers.nullValue()));
  }

  @Test
  @DisplayName("없는 밴드·삭제된 밴드는 404 BAND_004, 숫자가 아닌 id는 COMMON_004, 토큰이 없으면 AUTH_001")
  void notFoundAndInvalid() throws Exception {
    Long viewer = newUser("구경").getId();
    long deletedId = createBand(newUser("대표").getId()).get("bandId").asLong();
    Band deleted = bandRepository.findById(deletedId).orElseThrow();
    ReflectionTestUtils.setField(deleted, "status", BandStatus.DELETED);
    bandRepository.saveAndFlush(deleted);

    profile(viewer, deletedId)
        .andExpect(status().isNotFound())
        .andExpect(jsonPath("$.code").value("BAND_004"));
    profile(viewer, Long.MAX_VALUE)
        .andExpect(status().isNotFound())
        .andExpect(jsonPath("$.code").value("BAND_004"));
    profile(viewer, "abc")
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("COMMON_004"));
    mockMvc
        .perform(get("/api/v1/bands/" + deletedId))
        .andExpect(status().isUnauthorized())
        .andExpect(jsonPath("$.code").value("AUTH_001"));
  }
}
