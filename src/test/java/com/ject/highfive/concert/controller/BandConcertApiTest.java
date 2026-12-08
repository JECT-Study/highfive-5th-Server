package com.ject.highfive.concert.controller;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.ject.highfive.band.entity.Band;
import com.ject.highfive.band.entity.BandMember;
import com.ject.highfive.band.repository.BandMemberRepository;
import com.ject.highfive.band.repository.BandRepository;
import com.ject.highfive.concert.entity.Concert;
import com.ject.highfive.concert.entity.ConcertTeam;
import com.ject.highfive.concert.entity.Genre;
import com.ject.highfive.concert.repository.ConcertRepository;
import com.ject.highfive.concert.repository.ConcertTeamRepository;
import com.ject.highfive.global.config.ClockConfig;
import com.ject.highfive.global.security.jwt.JwtTokenProvider;
import com.ject.highfive.support.BandFixture;
import com.ject.highfive.user.entity.User;
import com.ject.highfive.user.repository.UserRepository;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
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

// 밴드 프로필의 "우리 밴드 공연" 목록 API를 실제 DB(H2)까지 거쳐 확인한다
@SpringBootTest
@AutoConfigureMockMvc
class BandConcertApiTest {

  private static final LocalDateTime JOINED_AT = LocalDateTime.of(2026, 1, 1, 0, 0);

  @Autowired MockMvc mockMvc;
  @Autowired JwtTokenProvider jwtTokenProvider;
  @Autowired UserRepository userRepository;
  @Autowired BandRepository bandRepository;
  @Autowired BandMemberRepository bandMemberRepository;
  @Autowired ConcertRepository concertRepository;
  @Autowired ConcertTeamRepository concertTeamRepository;

  private static LocalDate today() {
    return LocalDate.now(ClockConfig.SERVER_ZONE);
  }

  private User newUser() {
    return userRepository.save(User.signUp());
  }

  private Band bandOf(User leader, String name) {
    Band band = bandRepository.save(BandFixture.band(name));
    bandMemberRepository.save(BandMember.leader(band, leader, JOINED_AT));
    return band;
  }

  private Concert concert(
      Band host, String title, LocalDate performDate, String region, String posterImageUrl) {
    Concert concert =
        concertRepository.save(
            Concert.builder()
                .hostBandId(host.getId())
                .createdBy(1L)
                .title(title)
                .recruitTeamCount(3)
                .performDate(performDate)
                .startTime(performDate == null ? null : LocalTime.of(19, 30))
                .region(region)
                .posterImageUrl(posterImageUrl)
                .genres(List.of(Genre.ROCK))
                .build());
    join(concert, host);
    return concert;
  }

  private ConcertTeam join(Concert concert, Band band) {
    return concertTeamRepository.save(
        ConcertTeam.builder().concert(concert).bandId(band.getId()).build());
  }

  private ResultActions bandConcerts(User viewer, Long bandId) throws Exception {
    return mockMvc.perform(
        get("/api/v1/bands/{bandId}/concerts", bandId)
            .header(
                HttpHeaders.AUTHORIZATION,
                "Bearer " + jwtTokenProvider.createAccessToken(viewer.getId())));
  }

  @Test
  @DisplayName("다른 팀 회원도 이 밴드의 끝나지 않은 주최·참여 공연을 가까운 날짜 순(미정 맨 뒤)으로 조회한다")
  void listsOngoingHostAndGuestConcertsOrderedByDate() throws Exception {
    Band target = bandOf(newUser(), "대상밴드");
    Band hostBand = bandOf(newUser(), "주최밴드");
    Band guestBand = bandOf(newUser(), "게스트밴드");

    final Concert undecided = concert(target, "날짜 미정 공연", null, null, null);
    Concert guestConcert =
        concert(hostBand, "게스트 참여 공연", today().plusDays(10), "서울 마포구", "https://img/g.png");
    join(guestConcert, target);
    ConcertTeam kicked = join(guestConcert, guestBand);
    kicked.kick();
    concertTeamRepository.save(kicked);

    Concert todayHost = concert(target, "오늘 주최 공연", today(), "부산 해운대구", "https://img/t.png");
    todayHost.startSelling();
    concertRepository.save(todayHost);
    join(todayHost, hostBand);
    join(todayHost, guestBand);

    // 끝난 공연·삭제된 공연·빠진 팀 공연은 제외된다
    concert(target, "어제 끝난 공연", today().minusDays(1), "서울 강남구", null);
    Concert deleted = concert(target, "삭제 공연", today().plusDays(1), "서울 강남구", null);
    ReflectionTestUtils.setField(deleted, "deletedAt", LocalDateTime.now());
    concertRepository.save(deleted);
    Concert leftConcert = concert(hostBand, "나간 공연", today().plusDays(2), "서울 강남구", null);
    ConcertTeam left = join(leftConcert, target);
    left.leave();
    concertTeamRepository.save(left);

    bandConcerts(newUser(), target.getId())
        .andExpect(status().isOk())
        .andExpect(
            jsonPath("$.data.concerts[*].concertId")
                .value(
                    Matchers.contains(
                        todayHost.getId().intValue(),
                        guestConcert.getId().intValue(),
                        undecided.getId().intValue())))
        .andExpect(jsonPath("$.data.concerts[0].title").value("오늘 주최 공연"))
        .andExpect(jsonPath("$.data.concerts[0].posterImageUrl").value("https://img/t.png"))
        .andExpect(jsonPath("$.data.concerts[0].performDate").value(today().toString()))
        .andExpect(jsonPath("$.data.concerts[0].startTime").value("19:30:00"))
        .andExpect(jsonPath("$.data.concerts[0].region").value("부산 해운대구"))
        .andExpect(jsonPath("$.data.concerts[0].status").value("SELLING"))
        .andExpect(jsonPath("$.data.concerts[0].isHost").value(true))
        .andExpect(jsonPath("$.data.concerts[0].teamCount").value(3))
        .andExpect(jsonPath("$.data.concerts[1].isHost").value(false))
        .andExpect(jsonPath("$.data.concerts[1].status").value("PREPARING"))
        .andExpect(jsonPath("$.data.concerts[1].teamCount").value(2))
        .andExpect(jsonPath("$.data.concerts[2].posterImageUrl").value(Matchers.nullValue()))
        .andExpect(jsonPath("$.data.concerts[2].performDate").value(Matchers.nullValue()))
        .andExpect(jsonPath("$.data.concerts[2].startTime").value(Matchers.nullValue()))
        .andExpect(jsonPath("$.data.concerts[2].region").value(Matchers.nullValue()))
        .andExpect(jsonPath("$.data.concerts[2].isHost").value(true))
        .andExpect(jsonPath("$.data.concerts[2].teamCount").value(1));
  }

  @Test
  @DisplayName("진행 중인 공연이 없으면 빈 배열을 돌려준다")
  void returnsEmptyArrayWhenNoOngoingConcerts() throws Exception {
    Band band = bandOf(newUser(), "공연없는밴드");
    concert(band, "이미 끝난 공연", today().minusDays(2), "서울 마포구", null);

    bandConcerts(newUser(), band.getId())
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.concerts").isArray())
        .andExpect(jsonPath("$.data.concerts").isEmpty());
  }

  @Test
  @DisplayName("없는 밴드나 삭제된 밴드는 404 BAND_004")
  void unknownOrDeletedBandIsNotFound() throws Exception {
    User viewer = newUser();
    Band deleted = bandOf(newUser(), "삭제된밴드");
    deleted.delete(LocalDateTime.now());
    bandRepository.save(deleted);

    bandConcerts(viewer, Long.MAX_VALUE)
        .andExpect(status().isNotFound())
        .andExpect(jsonPath("$.code").value("BAND_004"));
    bandConcerts(viewer, deleted.getId())
        .andExpect(status().isNotFound())
        .andExpect(jsonPath("$.code").value("BAND_004"));
  }

  @Test
  @DisplayName("토큰이 없으면 401 AUTH_001, 숫자가 아닌 bandId는 400 COMMON_004")
  void unauthenticatedAndInvalidBandId() throws Exception {
    mockMvc
        .perform(get("/api/v1/bands/1/concerts"))
        .andExpect(status().isUnauthorized())
        .andExpect(jsonPath("$.code").value("AUTH_001"));

    mockMvc
        .perform(
            get("/api/v1/bands/abc/concerts")
                .header(
                    HttpHeaders.AUTHORIZATION,
                    "Bearer " + jwtTokenProvider.createAccessToken(newUser().getId())))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("COMMON_004"));
  }
}
