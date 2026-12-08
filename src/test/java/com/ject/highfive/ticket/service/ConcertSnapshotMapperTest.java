package com.ject.highfive.ticket.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.given;

import com.ject.highfive.band.entity.Band;
import com.ject.highfive.band.entity.BandStatus;
import com.ject.highfive.band.repository.BandRepository;
import com.ject.highfive.concert.entity.Concert;
import com.ject.highfive.concert.entity.ConcertTeam;
import com.ject.highfive.concert.entity.ConcertTeamStatus;
import com.ject.highfive.concert.entity.SetlistItem;
import com.ject.highfive.concert.entity.SetlistSongType;
import com.ject.highfive.concert.repository.ConcertTeamRepository;
import com.ject.highfive.concert.repository.SetlistItemRepository;
import com.ject.highfive.support.BandFixture;
import com.ject.highfive.support.ConcertFixture;
import com.ject.highfive.ticket.dto.ConcertSnapshot;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;
import tools.jackson.databind.json.JsonMapper;

@ExtendWith(MockitoExtension.class)
class ConcertSnapshotMapperTest {

  private static final String HEAD =
      "{\"title\":\"공연\",\"genres\":[],\"performDate\":\"2999-12-20\",\"startTime\":null,"
          + "\"endTime\":null,\"region\":null,\"place\":null,\"address\":null,"
          + "\"posterImageUrl\":null,\"teams\":[{\"bandId\":1,\"bandName\":\"밴드\","
          + "\"lineupOrder\":1,\"setlist\":[";
  private static final String TAIL = "]}]}";

  @Mock ConcertTeamRepository concertTeamRepository;
  @Mock BandRepository bandRepository;
  @Mock SetlistItemRepository setlistItemRepository;

  private ConcertSnapshotMapper mapper;

  @BeforeEach
  void setUp() {
    mapper =
        new ConcertSnapshotMapper(
            concertTeamRepository,
            bandRepository,
            setlistItemRepository,
            JsonMapper.builder().build());
  }

  @Test
  @DisplayName("type이 없는 기존 스냅샷 JSON도 읽히고 곡 종류는 null이다")
  void readsLegacySongWithoutType() {
    String legacy = HEAD + "{\"title\":\"옛 곡\",\"artist\":\"가수\"}" + TAIL;

    ConcertSnapshot.Song song = mapper.read(legacy).teams().get(0).setlist().get(0);

    assertThat(song.title()).isEqualTo("옛 곡");
    assertThat(song.type()).isNull();
  }

  @Test
  @DisplayName("스냅샷을 만들면 곡 종류가 함께 저장된다")
  void writesSongType() {
    Concert concert = ConcertFixture.concert(3L);
    ReflectionTestUtils.setField(concert, "id", 10L);
    ConcertTeam team = ConcertTeam.builder().concert(concert).bandId(3L).lineupOrder(1).build();
    ReflectionTestUtils.setField(team, "id", 100L);
    Band band = BandFixture.band("밴드");
    ReflectionTestUtils.setField(band, "id", 3L);
    given(concertTeamRepository.findLineup(10L, ConcertTeamStatus.JOINED))
        .willReturn(List.of(team));
    given(bandRepository.findAllByIdInAndStatus(List.of(3L), BandStatus.ACTIVE))
        .willReturn(List.of(band));
    given(
            setlistItemRepository.findByConcertTeamIdInOrderByConcertTeamIdAscPlayOrderAsc(
                List.of(100L)))
        .willReturn(
            List.of(
                SetlistItem.builder()
                    .concertTeamId(100L)
                    .songType(SetlistSongType.SEARCHED)
                    .songTitle("Wonderwall")
                    .artist("Oasis")
                    .playOrder(1)
                    .build(),
                SetlistItem.builder()
                    .concertTeamId(100L)
                    .songType(SetlistSongType.ORIGINAL)
                    .songTitle("자작곡")
                    .playOrder(2)
                    .build()));

    ConcertSnapshot snapshot = mapper.read(mapper.write(concert));

    assertThat(snapshot.teams().get(0).setlist())
        .extracting(ConcertSnapshot.Song::type)
        .containsExactly(SetlistSongType.SEARCHED, SetlistSongType.ORIGINAL);
  }

  @Test
  @DisplayName("SEARCHED 곡만 빼고 ORIGINAL과 종류를 모르는(null) 곡은 남긴다")
  void withoutSearchedSongs() {
    String json =
        HEAD
            + "{\"title\":\"검색 곡\",\"artist\":\"가수\",\"type\":\"SEARCHED\"},"
            + "{\"title\":\"자작곡\",\"artist\":null,\"type\":\"ORIGINAL\"},"
            + "{\"title\":\"종류 모르는 곡\",\"artist\":\"가수\"}"
            + TAIL;

    ConcertSnapshot cleaned = mapper.read(mapper.withoutSearchedSongs(json));

    assertThat(cleaned.teams().get(0).setlist())
        .extracting(ConcertSnapshot.Song::title)
        .containsExactly("자작곡", "종류 모르는 곡");
    assertThat(cleaned.title()).isEqualTo("공연");
  }

  @Test
  @DisplayName("이미 걸러낸 JSON을 다시 걸러도 같은 결과다")
  void withoutSearchedSongsIsIdempotent() {
    String once =
        mapper.withoutSearchedSongs(
            HEAD + "{\"title\":\"검색 곡\",\"artist\":\"가수\",\"type\":\"SEARCHED\"}" + TAIL);

    assertThat(mapper.withoutSearchedSongs(once)).isEqualTo(once);
  }
}
