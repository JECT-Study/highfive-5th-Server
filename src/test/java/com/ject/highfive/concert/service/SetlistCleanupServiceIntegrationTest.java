package com.ject.highfive.concert.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.ject.highfive.band.entity.Band;
import com.ject.highfive.band.repository.BandRepository;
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
import com.ject.highfive.support.TicketPageFixture;
import com.ject.highfive.ticket.dto.ConcertSnapshot;
import com.ject.highfive.ticket.entity.TicketPage;
import com.ject.highfive.ticket.repository.TicketPageRepository;
import com.ject.highfive.ticket.service.ConcertSnapshotMapper;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.util.ReflectionTestUtils;

@MySqlIntegrationTest
class SetlistCleanupServiceIntegrationTest {

  private static final LocalDate PERFORM_DATE = LocalDate.of(2999, 12, 20);
  private static final LocalDate NEXT_DAY = PERFORM_DATE.plusDays(1);
  private static final String SNAPSHOT_HEAD =
      "{\"title\":\"공연\",\"genres\":[],\"performDate\":\"2999-12-20\",\"startTime\":null,"
          + "\"endTime\":null,\"region\":null,\"place\":null,\"address\":null,"
          + "\"posterImageUrl\":null,\"teams\":[{\"bandId\":1,\"bandName\":\"밴드\","
          + "\"lineupOrder\":1,\"setlist\":[";
  private static final String SNAPSHOT_TAIL = "]}]}";
  private static final String SEARCHED_AND_ORIGINAL =
      SNAPSHOT_HEAD
          + "{\"title\":\"검색 곡\",\"artist\":\"가수\",\"type\":\"SEARCHED\"},"
          + "{\"title\":\"자작곡\",\"artist\":null,\"type\":\"ORIGINAL\"}"
          + SNAPSHOT_TAIL;
  private static final String UNTYPED_ONLY =
      SNAPSHOT_HEAD + "{\"title\":\"종류 모르는 곡\",\"artist\":\"가수\"}" + SNAPSHOT_TAIL;

  @Autowired SetlistCleanupService cleanupService;
  @Autowired SetlistItemRepository setlistItemRepository;
  @Autowired TicketPageRepository ticketPageRepository;
  @Autowired ConcertSnapshotMapper snapshotMapper;
  @Autowired ConcertRepository concertRepository;
  @Autowired ConcertTeamRepository concertTeamRepository;
  @Autowired BandRepository bandRepository;

  private Band band;
  private Concert concert;
  private ConcertTeam team;

  @BeforeEach
  void setUp() {
    band = bandRepository.saveAndFlush(BandFixture.band());
    concert = concertRepository.saveAndFlush(ConcertFixture.concert(band.getId()));
    team =
        concertTeamRepository.saveAndFlush(
            ConcertTeam.builder().concert(concert).bandId(band.getId()).lineupOrder(1).build());
  }

  @AfterEach
  void cleanUp() {
    ticketPageRepository.deleteAll();
    setlistItemRepository.deleteAll();
    concertTeamRepository.deleteAll();
    concertRepository.deleteAll();
    bandRepository.delete(band);
  }

  private void saveSong(Long teamId, SetlistSongType type, String title, int order) {
    boolean searched = type == SetlistSongType.SEARCHED;
    setlistItemRepository.saveAndFlush(
        SetlistItem.builder()
            .concertTeamId(teamId)
            .songType(type)
            .songTitle(title)
            .artist(searched ? "가수" : null)
            .trackId(searched ? "t" + order : null)
            .durationSeconds(200)
            .playOrder(order)
            .build());
  }

  private TicketPage savePage(String snapshotJson) {
    TicketPage page = TicketPageFixture.ticketPage(concert.getId());
    page.replaceConcertSnapshot(snapshotJson);
    return ticketPageRepository.saveAndFlush(page);
  }

  private List<String> snapshotTitles(TicketPage page) {
    String json = ticketPageRepository.findById(page.getId()).orElseThrow().getConcertSnapshot();
    return snapshotMapper.read(json).teams().get(0).setlist().stream()
        .map(ConcertSnapshot.Song::title)
        .toList();
  }

  @Test
  @DisplayName("끝난 공연의 SEARCHED 곡은 setlist_items와 스냅샷에서 지우고 ORIGINAL은 남긴다")
  void deletesSearchedOfEndedConcert() {
    saveSong(team.getId(), SetlistSongType.SEARCHED, "검색 곡", 1);
    saveSong(team.getId(), SetlistSongType.ORIGINAL, "자작곡", 2);
    TicketPage page = savePage(SEARCHED_AND_ORIGINAL);

    int deleted = cleanupService.deleteSearchedSongsOfEndedConcerts(NEXT_DAY);

    assertThat(deleted).isEqualTo(1);
    assertThat(setlistItemRepository.findByConcertTeamIdOrderByPlayOrderAsc(team.getId()))
        .extracting(SetlistItem::getSongTitle)
        .containsExactly("자작곡");
    assertThat(snapshotTitles(page)).containsExactly("자작곡");
  }

  @Test
  @DisplayName("공연 당일에는 지우지 않는다")
  void keepsOnTheDay() {
    saveSong(team.getId(), SetlistSongType.SEARCHED, "검색 곡", 1);
    TicketPage page = savePage(SEARCHED_AND_ORIGINAL);

    assertThat(cleanupService.deleteSearchedSongsOfEndedConcerts(PERFORM_DATE)).isZero();

    assertThat(setlistItemRepository.findByConcertTeamIdOrderByPlayOrderAsc(team.getId()))
        .hasSize(1);
    assertThat(snapshotTitles(page)).containsExactly("검색 곡", "자작곡");
  }

  @Test
  @DisplayName("날짜가 미정인 공연은 아주 먼 미래 날짜로 실행해도 지우지 않는다")
  void keepsUndatedConcert() {
    Concert undated = ConcertFixture.concert(band.getId());
    ReflectionTestUtils.setField(undated, "performDate", null);
    undated = concertRepository.saveAndFlush(undated);
    ConcertTeam undatedTeam =
        concertTeamRepository.saveAndFlush(
            ConcertTeam.builder().concert(undated).bandId(band.getId()).build());
    saveSong(undatedTeam.getId(), SetlistSongType.SEARCHED, "날짜 미정 공연의 곡", 1);

    cleanupService.deleteSearchedSongsOfEndedConcerts(LocalDate.of(9999, 1, 1));

    assertThat(setlistItemRepository.findByConcertTeamIdOrderByPlayOrderAsc(undatedTeam.getId()))
        .hasSize(1);
  }

  @Test
  @DisplayName("두 번 실행해도 결과가 같고 type이 null인 기존 스냅샷 곡은 남는다")
  void idempotentAndKeepsUntypedSongs() {
    saveSong(team.getId(), SetlistSongType.SEARCHED, "검색 곡", 1);
    TicketPage untyped = savePage(UNTYPED_ONLY);

    int first = cleanupService.deleteSearchedSongsOfEndedConcerts(NEXT_DAY);
    int second = cleanupService.deleteSearchedSongsOfEndedConcerts(NEXT_DAY);

    assertThat(first).isEqualTo(1);
    assertThat(second).isZero();
    assertThat(snapshotTitles(untyped)).containsExactly("종류 모르는 곡");
  }

  @Test
  @DisplayName("ConcertSnapshotMapper가 만든 JSON도 정리 쿼리가 찾아 SEARCHED 곡을 지운다")
  void cleansSnapshotWrittenByMapper() {
    saveSong(team.getId(), SetlistSongType.SEARCHED, "검색 곡", 1);
    saveSong(team.getId(), SetlistSongType.ORIGINAL, "자작곡", 2);
    TicketPage page = savePage(snapshotMapper.write(concert));
    assertThat(snapshotTitles(page)).containsExactly("검색 곡", "자작곡");

    cleanupService.deleteSearchedSongsOfEndedConcerts(NEXT_DAY);

    assertThat(snapshotTitles(page)).containsExactly("자작곡");
  }
}
