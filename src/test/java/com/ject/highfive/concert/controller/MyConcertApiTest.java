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

// 내 공연 목록을 실제 DB(H2)까지 거쳐 확인한다. 다른 테스트의 공연은 내 밴드가 없어 섞이지 않는다
@SpringBootTest
@AutoConfigureMockMvc
class MyConcertApiTest {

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

  // performDate가 null이면 날짜 미정
  private Concert concert(Band host, String title, LocalDate performDate) {
    Concert concert =
        concertRepository.save(
            Concert.builder()
                .hostBandId(host.getId())
                .createdBy(1L)
                .title(title)
                .recruitTeamCount(3)
                .performDate(performDate)
                .startTime(performDate == null ? null : LocalTime.of(19, 0))
                .region(performDate == null ? null : "서울 마포구")
                .place(performDate == null ? null : "홍대 롤링홀")
                .genres(List.of(Genre.ROCK))
                .build());
    join(concert, host);
    return concert;
  }

  private ConcertTeam join(Concert concert, Band band) {
    return concertTeamRepository.save(
        ConcertTeam.builder().concert(concert).bandId(band.getId()).build());
  }

  private ResultActions myConcerts(User user, String type) throws Exception {
    return mockMvc.perform(
        get("/api/v1/users/me/concerts")
            .param("type", type)
            .header(
                HttpHeaders.AUTHORIZATION,
                "Bearer " + jwtTokenProvider.createAccessToken(user.getId())));
  }

  @Test
  @DisplayName("진행 중은 오늘·이후 공연을 가까운 날짜 순으로, 날짜 미정은 맨 뒤에 준다")
  void ongoingOrderedByDateWithUndecidedLast() throws Exception {
    User me = newUser();
    Band myBand = bandOf(me, "새벽세시");
    Concert undecided = concert(myBand, "미정 공연", null);
    Concert later = concert(myBand, "다음 달 공연", today().plusMonths(1));
    Concert todayConcert = concert(myBand, "오늘 공연", today());
    concert(myBand, "어제 공연", today().minusDays(1));

    myConcerts(me, "ONGOING")
        .andExpect(status().isOk())
        .andExpect(
            jsonPath("$.data.content[*].concertId")
                .value(
                    Matchers.contains(
                        todayConcert.getId().intValue(),
                        later.getId().intValue(),
                        undecided.getId().intValue())))
        .andExpect(jsonPath("$.data.content[0].title").value("오늘 공연"))
        .andExpect(jsonPath("$.data.content[0].startTime").value("19:00:00"))
        .andExpect(jsonPath("$.data.content[0].region").value("서울 마포구"))
        .andExpect(jsonPath("$.data.content[0].place").value("홍대 롤링홀"))
        .andExpect(jsonPath("$.data.content[0].status").value("PREPARING"))
        .andExpect(jsonPath("$.data.content[0].isHost").value(true))
        .andExpect(jsonPath("$.data.content[0].myBands[0].name").value("새벽세시"))
        .andExpect(jsonPath("$.data.content[2].performDate").value(Matchers.nullValue()))
        .andExpect(jsonPath("$.data.content[2].region").value(Matchers.nullValue()))
        .andExpect(jsonPath("$.data.totalElements").value(3))
        .andExpect(jsonPath("$.data.page").value(1));
  }

  @Test
  @DisplayName("지난 공연은 어제까지의 공연을 최근 순으로 주고, 판매 중이었어도 status는 ENDED다")
  void pastOrderedByLatest() throws Exception {
    User me = newUser();
    Band myBand = bandOf(me, "노을");
    Concert yesterday = concert(myBand, "어제 공연", today().minusDays(1));
    yesterday.startSelling();
    concertRepository.save(yesterday);
    concert(myBand, "오늘 공연", today());
    concert(myBand, "미정 공연", null);
    Concert lastWeek = concert(myBand, "지난주 공연", today().minusWeeks(1));

    myConcerts(me, "PAST")
        .andExpect(status().isOk())
        .andExpect(
            jsonPath("$.data.content[*].concertId")
                .value(
                    Matchers.contains(yesterday.getId().intValue(), lastWeek.getId().intValue())))
        .andExpect(jsonPath("$.data.content[*].status").value(Matchers.contains("ENDED", "ENDED")));
  }

  @Test
  @DisplayName("마지막 페이지를 넘기면 빈 목록이지만 전체 개수는 그대로 준다")
  void pageBeyondLastKeepsTotal() throws Exception {
    User me = newUser();
    Band myBand = bandOf(me, "끝페이지");
    concert(myBand, "하나뿐인 공연", today().plusDays(1));

    mockMvc
        .perform(
            get("/api/v1/users/me/concerts")
                .param("type", "ONGOING")
                .param("page", "2")
                .param("size", "1")
                .header(
                    HttpHeaders.AUTHORIZATION,
                    "Bearer " + jwtTokenProvider.createAccessToken(me.getId())))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.content").isEmpty())
        .andExpect(jsonPath("$.data.page").value(2))
        .andExpect(jsonPath("$.data.totalElements").value(1))
        .andExpect(jsonPath("$.data.hasNext").value(false));
  }

  @Test
  @DisplayName("게스트로 참여한 공연은 isHost false, 두 팀으로 참여하면 한 번만 나오고 내 밴드가 둘 다 담긴다")
  void guestAndTwoTeamsInSameConcert() throws Exception {
    User me = newUser();
    User other = newUser();
    Band first = bandOf(me, "첫째밴드");
    Band second = bandOf(me, "둘째밴드");
    Band otherBand = bandOf(other, "남의밴드");
    Concert concert = concert(otherBand, "남의 공연", today().plusDays(3));
    join(concert, first);
    join(concert, second);

    myConcerts(me, "ONGOING")
        .andExpect(jsonPath("$.data.content.length()").value(1))
        .andExpect(jsonPath("$.data.content[0].isHost").value(false))
        .andExpect(
            jsonPath("$.data.content[0].myBands[*].name").value(Matchers.contains("첫째밴드", "둘째밴드")));
  }

  @Test
  @DisplayName("삭제된 공연, 빠지거나 내보내진 팀의 공연, 내가 나간 밴드·삭제된 밴드의 공연은 빠진다")
  void excludesDeletedLeftAndOtherConcerts() throws Exception {
    User me = newUser();
    User other = newUser();
    Band myBand = bandOf(me, "남은밴드");
    Band leftBand = bandOf(other, "나간밴드");
    BandMember leftMembership =
        bandMemberRepository.save(BandMember.member(leftBand, me, JOINED_AT));
    leftMembership.removeFromBand(JOINED_AT.plusDays(1));
    bandMemberRepository.save(leftMembership);
    Band otherBand = bandOf(other, "남의밴드");

    Concert deleted = concert(myBand, "삭제된 공연", today().plusDays(1));
    ReflectionTestUtils.setField(deleted, "deletedAt", LocalDateTime.now());
    concertRepository.save(deleted);
    Concert kicked = concert(otherBand, "내보내진 공연", today().plusDays(2));
    ConcertTeam kickedTeam = join(kicked, myBand);
    kickedTeam.kick();
    concertTeamRepository.save(kickedTeam);
    Concert left = concert(otherBand, "스스로 빠진 공연", today().plusDays(2));
    ConcertTeam leftTeam = join(left, myBand);
    leftTeam.leave();
    concertTeamRepository.save(leftTeam);
    Band deletedBand = bandOf(me, "삭제된밴드");
    concert(deletedBand, "삭제된 밴드 공연", today().plusDays(3));
    deletedBand.delete(LocalDateTime.now());
    bandRepository.save(deletedBand);
    concert(leftBand, "나간 밴드 공연", today().plusDays(3));
    concert(otherBand, "남의 공연", today().plusDays(4));
    Concert mine = concert(myBand, "내 공연", today().plusDays(5));

    myConcerts(me, "ONGOING")
        .andExpect(
            jsonPath("$.data.content[*].concertId")
                .value(Matchers.contains(mine.getId().intValue())));
  }

  @Test
  @DisplayName("속한 밴드가 없으면 빈 페이지, size는 최대 100이다")
  void noBandGivesEmptyPage() throws Exception {
    mockMvc
        .perform(
            get("/api/v1/users/me/concerts")
                .param("type", "ONGOING")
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
  @DisplayName("size가 1보다 작으면 기본 10, page가 10000을 넘으면 COMMON_004")
  void pageSizeBoundaries() throws Exception {
    String bearer = "Bearer " + jwtTokenProvider.createAccessToken(newUser().getId());
    mockMvc
        .perform(
            get("/api/v1/users/me/concerts")
                .param("type", "ONGOING")
                .param("size", "0")
                .header(HttpHeaders.AUTHORIZATION, bearer))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.size").value(10));
    mockMvc
        .perform(
            get("/api/v1/users/me/concerts")
                .param("type", "ONGOING")
                .param("page", "10001")
                .header(HttpHeaders.AUTHORIZATION, bearer))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("COMMON_004"));
  }

  @Test
  @DisplayName("type이 없거나 목록에 없는 값이면 COMMON_004, 토큰이 없으면 AUTH_001")
  void invalidTypeAndUnauthenticated() throws Exception {
    User me = newUser();
    mockMvc
        .perform(
            get("/api/v1/users/me/concerts")
                .header(
                    HttpHeaders.AUTHORIZATION,
                    "Bearer " + jwtTokenProvider.createAccessToken(me.getId())))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("COMMON_004"));
    myConcerts(me, "ENDED")
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("COMMON_004"));
    mockMvc
        .perform(get("/api/v1/users/me/concerts").param("type", "ONGOING"))
        .andExpect(status().isUnauthorized())
        .andExpect(jsonPath("$.code").value("AUTH_001"));
  }
}
