package com.ject.highfive.concert.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.ject.highfive.band.entity.Band;
import com.ject.highfive.band.entity.BandMember;
import com.ject.highfive.band.repository.BandMemberRepository;
import com.ject.highfive.band.repository.BandRepository;
import com.ject.highfive.concert.dto.LineupResponse;
import com.ject.highfive.concert.dto.SetlistResponse;
import com.ject.highfive.concert.dto.SetlistSaveRequest;
import com.ject.highfive.concert.dto.SetlistSongRequest;
import com.ject.highfive.concert.dto.SetlistSongResponse;
import com.ject.highfive.concert.entity.Concert;
import com.ject.highfive.concert.entity.ConcertTeam;
import com.ject.highfive.concert.entity.SetlistItem;
import com.ject.highfive.concert.entity.SetlistSongType;
import com.ject.highfive.concert.repository.ConcertRepository;
import com.ject.highfive.concert.repository.ConcertTeamRepository;
import com.ject.highfive.concert.repository.SetlistItemRepository;
import com.ject.highfive.support.BandFixture;
import com.ject.highfive.support.ConcertFixture;
import com.ject.highfive.support.MySqlIntegrationTest;
import com.ject.highfive.user.entity.User;
import com.ject.highfive.user.repository.UserRepository;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.stream.IntStream;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

// 실제 MySQL에서 저장→조회 왕복과, 같은 팀 동시 저장 때 팀 행 락이 순서 번호를 지켜 주는지 본다
@MySqlIntegrationTest
class SetlistServiceIntegrationTest {

  @Autowired SetlistService setlistService;
  @Autowired ConcertQueryService concertQueryService;
  @Autowired SetlistItemRepository setlistItemRepository;
  @Autowired ConcertTeamRepository concertTeamRepository;
  @Autowired ConcertRepository concertRepository;
  @Autowired UserRepository userRepository;
  @Autowired BandRepository bandRepository;
  @Autowired BandMemberRepository bandMemberRepository;

  private User leaderUser;
  private User memberUser;
  private User otherUser;
  private Band band;
  private Band otherBand;
  private BandMember leader;
  private BandMember member;
  private BandMember otherLeader;
  private Concert concert;
  private ConcertTeam team;
  private ConcertTeam otherTeam;

  @BeforeEach
  void setUp() {
    leaderUser = userRepository.saveAndFlush(User.signUp());
    memberUser = userRepository.saveAndFlush(User.signUp());
    otherUser = userRepository.saveAndFlush(User.signUp());
    band = bandRepository.saveAndFlush(BandFixture.band());
    otherBand = bandRepository.saveAndFlush(BandFixture.band());
    leader =
        bandMemberRepository.saveAndFlush(BandMember.leader(band, leaderUser, LocalDateTime.now()));
    member =
        bandMemberRepository.saveAndFlush(BandMember.member(band, memberUser, LocalDateTime.now()));
    otherLeader =
        bandMemberRepository.saveAndFlush(
            BandMember.leader(otherBand, otherUser, LocalDateTime.now()));
    concert = concertRepository.saveAndFlush(ConcertFixture.concert(band.getId()));
    team =
        concertTeamRepository.saveAndFlush(
            ConcertTeam.builder().concert(concert).bandId(band.getId()).lineupOrder(1).build());
    otherTeam =
        concertTeamRepository.saveAndFlush(
            ConcertTeam.builder()
                .concert(concert)
                .bandId(otherBand.getId())
                .lineupOrder(2)
                .build());
  }

  @AfterEach
  void cleanUp() {
    setlistItemRepository.deleteAll();
    concertTeamRepository.deleteAll();
    concertRepository.deleteAll();
    bandMemberRepository.deleteAll(List.of(leader, member, otherLeader));
    bandRepository.deleteAll(List.of(band, otherBand));
    userRepository.deleteAll(List.of(leaderUser, memberUser, otherUser));
  }

  private static SetlistSaveRequest listOf(String prefix, int count) {
    List<SetlistSongRequest> songs = new ArrayList<>();
    for (int i = 1; i <= count; i++) {
      songs.add(
          new SetlistSongRequest(SetlistSongType.ORIGINAL, prefix + i, null, null, 100 + i, null));
    }
    return new SetlistSaveRequest(songs);
  }

  @Test
  @DisplayName("저장한 곡을 조회하면 순서·종류·null 값이 그대로 나오고 재저장하면 교체된다")
  void roundTripAndReplace() {
    SetlistSaveRequest first =
        new SetlistSaveRequest(
            List.of(
                new SetlistSongRequest(SetlistSongType.ORIGINAL, "자작곡", null, null, null, null),
                new SetlistSongRequest(
                    SetlistSongType.SEARCHED, "Wonderwall", "abc123", "Oasis", 258, null)));

    setlistService.replace(concert.getId(), band.getId(), leaderUser.getId(), first);
    SetlistResponse saved = setlistService.get(concert.getId(), band.getId(), memberUser.getId());

    assertThat(saved.canEdit()).isTrue();
    assertThat(saved.isHost()).isTrue();
    assertThat(saved.songs())
        .extracting(SetlistSongResponse::songTitle)
        .containsExactly("자작곡", "Wonderwall");
    assertThat(saved.songs().get(0).artist()).isNull();
    assertThat(saved.songs().get(0).durationSeconds()).isNull();
    assertThat(saved.songs().get(1).externalUrl())
        .isEqualTo("https://open.spotify.com/track/abc123");

    setlistService.replace(concert.getId(), band.getId(), leaderUser.getId(), listOf("새곡", 1));
    assertThat(setlistService.get(concert.getId(), band.getId(), leaderUser.getId()).songs())
        .extracting(SetlistSongResponse::songTitle)
        .containsExactly("새곡1");

    setlistService.replace(
        concert.getId(), band.getId(), leaderUser.getId(), new SetlistSaveRequest(List.of()));
    assertThat(setlistService.get(concert.getId(), band.getId(), leaderUser.getId()).songs())
        .isEmpty();
  }

  @Test
  @DisplayName("저장하면 라인업(1.4)의 미리보기와 곡 수에 반영된다")
  void lineupReflectsSetlist() {
    setlistService.replace(concert.getId(), band.getId(), leaderUser.getId(), listOf("곡", 5));

    LineupResponse lineup = concertQueryService.getLineup(concert.getId(), leaderUser.getId());

    LineupResponse.TeamEntry mine = lineup.teams().get(0);
    assertThat(mine.setlistTotalCount()).isEqualTo(5);
    assertThat(mine.setlistPreview()).containsExactly("곡1", "곡2", "곡3");
  }

  @Test
  @DisplayName("같은 팀을 두 멤버가 동시에 저장해도 한쪽 목록이 정확히 남고 순서 번호가 겹치지 않는다")
  void concurrentSaveSameTeam() throws Exception {
    ExecutorService executor = Executors.newFixedThreadPool(2);
    try {
      for (int round = 0; round < 5; round++) {
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch go = new CountDownLatch(1);
        SetlistSaveRequest fromA = listOf("A", 7);
        SetlistSaveRequest fromB = listOf("B", 4);
        List<Future<?>> futures =
            List.of(
                executor.submit(() -> saveAfter(ready, go, leaderUser, fromA)),
                executor.submit(() -> saveAfter(ready, go, memberUser, fromB)));
        ready.await();
        go.countDown();
        for (Future<?> future : futures) {
          future.get(30, TimeUnit.SECONDS);
        }

        List<SetlistItem> rows =
            setlistItemRepository.findByConcertTeamIdOrderByPlayOrderAsc(team.getId());
        boolean isA = rows.size() == 7 && rows.get(0).getSongTitle().startsWith("A");
        boolean isB = rows.size() == 4 && rows.get(0).getSongTitle().startsWith("B");
        assertThat(isA || isB).as("한쪽 요청의 목록과 정확히 같아야 한다: %s", rows).isTrue();
        assertThat(rows)
            .extracting(SetlistItem::getPlayOrder)
            .containsExactlyElementsOf(IntStream.rangeClosed(1, rows.size()).boxed().toList());
        assertThat(rows).allMatch(row -> row.getSongTitle().startsWith(isA ? "A" : "B"));
      }
    } finally {
      executor.shutdownNow();
    }
  }

  @Test
  @DisplayName("다른 팀 동시 저장은 서로 막지 않고 각자의 목록이 남는다")
  void concurrentSaveDifferentTeams() throws Exception {
    ExecutorService executor = Executors.newFixedThreadPool(2);
    try {
      CountDownLatch ready = new CountDownLatch(2);
      CountDownLatch go = new CountDownLatch(1);
      List<Future<?>> futures =
          List.of(
              executor.submit(() -> saveAfter(ready, go, band.getId(), leaderUser, listOf("A", 3))),
              executor.submit(
                  () -> saveAfter(ready, go, otherBand.getId(), otherUser, listOf("B", 2))));
      ready.await();
      go.countDown();
      for (Future<?> future : futures) {
        future.get(30, TimeUnit.SECONDS);
      }

      assertThat(setlistItemRepository.findByConcertTeamIdOrderByPlayOrderAsc(team.getId()))
          .hasSize(3);
      assertThat(setlistItemRepository.findByConcertTeamIdOrderByPlayOrderAsc(otherTeam.getId()))
          .hasSize(2);
    } finally {
      executor.shutdownNow();
    }
  }

  private void saveAfter(
      CountDownLatch ready, CountDownLatch go, User user, SetlistSaveRequest request) {
    saveAfter(ready, go, band.getId(), user, request);
  }

  private void saveAfter(
      CountDownLatch ready, CountDownLatch go, Long bandId, User user, SetlistSaveRequest request) {
    ready.countDown();
    try {
      go.await();
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
      return;
    }
    setlistService.replace(concert.getId(), bandId, user.getId(), request);
  }
}
