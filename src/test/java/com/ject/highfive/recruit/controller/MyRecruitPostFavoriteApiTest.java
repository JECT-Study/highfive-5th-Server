package com.ject.highfive.recruit.controller;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.ject.highfive.concert.entity.Concert;
import com.ject.highfive.concert.entity.ConcertTeam;
import com.ject.highfive.concert.repository.ConcertRepository;
import com.ject.highfive.concert.repository.ConcertTeamRepository;
import com.ject.highfive.global.config.ClockConfig;
import com.ject.highfive.global.security.jwt.JwtTokenProvider;
import com.ject.highfive.recruit.entity.RecruitPost;
import com.ject.highfive.recruit.entity.RecruitPostFavorite;
import com.ject.highfive.recruit.entity.TeamType;
import com.ject.highfive.recruit.entity.WantedCareerLevel;
import com.ject.highfive.recruit.repository.RecruitPostFavoriteRepository;
import com.ject.highfive.recruit.repository.RecruitPostRepository;
import com.ject.highfive.support.ConcertFixture;
import com.ject.highfive.support.RecruitPostFixture;
import com.ject.highfive.user.entity.User;
import com.ject.highfive.user.repository.UserRepository;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import org.hamcrest.Matchers;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

// 내 찜 목록을 실제 DB(H2)까지 거쳐 확인한다. 사용자마다 새로 가입시켜 다른 테스트의 찜과 섞이지 않는다
@SpringBootTest
@AutoConfigureMockMvc
class MyRecruitPostFavoriteApiTest {

  private static final String URL = "/api/v1/users/me/recruit-post-favorites";

  @Autowired MockMvc mockMvc;
  @Autowired JwtTokenProvider jwtTokenProvider;
  @Autowired UserRepository userRepository;
  @Autowired ConcertRepository concertRepository;
  @Autowired ConcertTeamRepository concertTeamRepository;
  @Autowired RecruitPostRepository recruitPostRepository;
  @Autowired RecruitPostFavoriteRepository favoriteRepository;

  private User newUser() {
    return userRepository.save(User.signUp());
  }

  private RecruitPost post() {
    Concert concert = concertRepository.save(ConcertFixture.concert());
    return recruitPostRepository.save(RecruitPostFixture.recruitPost(concert));
  }

  private void favorite(User user, RecruitPost post) {
    favoriteRepository.save(
        RecruitPostFavorite.builder().userId(user.getId()).recruitPost(post).build());
  }

  private ResultActions myFavorites(User user) throws Exception {
    return mockMvc.perform(
        get(URL)
            .header(
                HttpHeaders.AUTHORIZATION,
                "Bearer " + jwtTokenProvider.createAccessToken(user.getId())));
  }

  @Test
  @DisplayName("공고를 만든 순서가 아니라 최근에 찜한 순으로 주고, isFavorite는 true다")
  void orderedByLatestFavorite() throws Exception {
    User me = newUser();
    RecruitPost first = post();
    RecruitPost second = post();
    concertTeamRepository.save(
        ConcertTeam.builder().concert(first.getConcert()).bandId(999L).build());
    favorite(me, second);
    favorite(me, first);
    // 다른 사용자가 찜한 공고는 섞이지 않는다
    favorite(newUser(), post());

    myFavorites(me)
        .andExpect(status().isOk())
        .andExpect(
            jsonPath("$.data.content[*].recruitPostId")
                .value(Matchers.contains(first.getId().intValue(), second.getId().intValue())))
        .andExpect(jsonPath("$.data.content[0].title").value("겨울 합동공연"))
        .andExpect(jsonPath("$.data.content[0].genres[0]").value("ROCK"))
        .andExpect(jsonPath("$.data.content[0].status").value("RECRUITING"))
        .andExpect(jsonPath("$.data.content[0].joinedTeamCount").value(1))
        .andExpect(
            jsonPath("$.data.content[*].isFavorite").value(Matchers.everyItem(Matchers.is(true))))
        .andExpect(jsonPath("$.data.totalElements").value(2))
        .andExpect(jsonPath("$.data.page").value(1));
  }

  // 마감일이 어제인(아직 직접 마감하지 않은) 공고
  private RecruitPost expiredPost() {
    Concert concert = concertRepository.save(ConcertFixture.concert());
    return recruitPostRepository.save(
        RecruitPost.builder()
            .concert(concert)
            .authorUserId(10L)
            .wantedCareerLevel(WantedCareerLevel.Y1_TO_3)
            .teamTypes(List.of(TeamType.ANYONE))
            .deadline(LocalDate.now(ClockConfig.SERVER_ZONE).minusDays(1))
            .description("어제 마감한 공고")
            .build());
  }

  @Test
  @DisplayName("직접 마감·마감일 지남 공고는 CLOSED로 남고, 삭제된 공고와 삭제된 공연의 공고는 빠진다")
  void keepsClosedAndExcludesDeleted() throws Exception {
    User me = newUser();
    RecruitPost closed = post();
    closed.close();
    recruitPostRepository.save(closed);
    RecruitPost deletedPost = post();
    RecruitPost deletedConcertPost = post();
    favorite(me, closed);
    favorite(me, deletedPost);
    favorite(me, deletedConcertPost);
    deletedPost.delete(LocalDateTime.now());
    recruitPostRepository.save(deletedPost);
    Concert deletedConcert = deletedConcertPost.getConcert();
    ReflectionTestUtils.setField(deletedConcert, "deletedAt", LocalDateTime.now());
    concertRepository.save(deletedConcert);
    RecruitPost expired = expiredPost();
    favorite(me, expired);

    myFavorites(me)
        .andExpect(
            jsonPath("$.data.content[*].recruitPostId")
                .value(Matchers.contains(expired.getId().intValue(), closed.getId().intValue())))
        .andExpect(
            jsonPath("$.data.content[*].status").value(Matchers.contains("CLOSED", "CLOSED")))
        .andExpect(jsonPath("$.data.totalElements").value(2));
  }

  @Test
  @DisplayName("마지막 페이지를 넘기면 빈 목록이지만 전체 개수는 그대로, size가 1보다 작으면 기본 10")
  void pageBeyondLastAndDefaultSize() throws Exception {
    User me = newUser();
    favorite(me, post());
    String bearer = "Bearer " + jwtTokenProvider.createAccessToken(me.getId());

    mockMvc
        .perform(
            get(URL)
                .param("page", "2")
                .param("size", "1")
                .header(HttpHeaders.AUTHORIZATION, bearer))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.content").isEmpty())
        .andExpect(jsonPath("$.data.page").value(2))
        .andExpect(jsonPath("$.data.totalElements").value(1))
        .andExpect(jsonPath("$.data.hasNext").value(false));
    mockMvc
        .perform(get(URL).param("size", "0").header(HttpHeaders.AUTHORIZATION, bearer))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.size").value(10))
        .andExpect(jsonPath("$.data.content.length()").value(1));
  }

  @Test
  @DisplayName("찜한 공고가 없으면 빈 페이지, page는 1부터, size는 최대 100이다")
  void emptyPageAndPaging() throws Exception {
    mockMvc
        .perform(
            get(URL)
                .param("page", "0")
                .param("size", "500")
                .header(
                    HttpHeaders.AUTHORIZATION,
                    "Bearer " + jwtTokenProvider.createAccessToken(newUser().getId())))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.content").isEmpty())
        .andExpect(jsonPath("$.data.page").value(1))
        .andExpect(jsonPath("$.data.size").value(100))
        .andExpect(jsonPath("$.data.totalElements").value(0))
        .andExpect(jsonPath("$.data.hasNext").value(false));
  }

  @Test
  @DisplayName("page가 10000을 넘으면 COMMON_004, 토큰이 없으면 AUTH_001")
  void invalidPageAndUnauthenticated() throws Exception {
    mockMvc
        .perform(
            get(URL)
                .param("page", "10001")
                .header(
                    HttpHeaders.AUTHORIZATION,
                    "Bearer " + jwtTokenProvider.createAccessToken(newUser().getId())))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("COMMON_004"));
    mockMvc
        .perform(get(URL))
        .andExpect(status().isUnauthorized())
        .andExpect(jsonPath("$.code").value("AUTH_001"));
  }
}
