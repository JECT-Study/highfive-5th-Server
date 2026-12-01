package com.ject.highfive.concert.repository;

import static org.assertj.core.api.Assertions.assertThat;

import com.ject.highfive.band.repository.BandRepository;
import com.ject.highfive.concert.entity.Concert;
import com.ject.highfive.concert.entity.ConcertTeam;
import com.ject.highfive.concert.entity.SetlistItem;
import com.ject.highfive.support.BandFixture;
import com.ject.highfive.support.ConcertFixture;
import com.ject.highfive.support.MySqlRepositoryTest;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.jpa.test.autoconfigure.TestEntityManager;

@MySqlRepositoryTest
class SetlistItemRepositoryTest {

  @Autowired SetlistItemRepository setlistItemRepository;
  @Autowired ConcertRepository concertRepository;
  @Autowired ConcertTeamRepository concertTeamRepository;
  @Autowired BandRepository bandRepository;
  @Autowired TestEntityManager em;

  private Long teamA;
  private Long teamB;

  @BeforeEach
  void saveTeams() {
    Long host = bandRepository.saveAndFlush(BandFixture.band()).getId();
    Long guest = bandRepository.saveAndFlush(BandFixture.band()).getId();
    Concert concert = concertRepository.saveAndFlush(ConcertFixture.concert(host));
    teamA = savedTeam(concert, host);
    teamB = savedTeam(concert, guest);
  }

  private Long savedTeam(Concert concert, Long bandId) {
    return concertTeamRepository
        .saveAndFlush(ConcertTeam.builder().concert(concert).bandId(bandId).build())
        .getId();
  }

  private void saveSong(Long teamId, String title, int order) {
    setlistItemRepository.saveAndFlush(
        SetlistItem.builder().concertTeamId(teamId).songTitle(title).playOrder(order).build());
  }

  @Test
  @DisplayName("팀 id 목록으로 읽으면 팀 순서, 그 안에서 곡 순서 오름차순이고 다른 팀 곡은 섞이지 않는다")
  void findsByTeamIdsOrderedByTeamThenPlayOrder() {
    saveSong(teamB, "B-1", 1);
    saveSong(teamA, "A-3", 3);
    saveSong(teamA, "A-1", 1);
    saveSong(teamA, "A-2", 2);

    List<SetlistItem> both =
        setlistItemRepository.findByConcertTeamIdInOrderByConcertTeamIdAscPlayOrderAsc(
            List.of(teamB, teamA));
    List<SetlistItem> onlyA =
        setlistItemRepository.findByConcertTeamIdInOrderByConcertTeamIdAscPlayOrderAsc(
            List.of(teamA));

    assertThat(both)
        .extracting(SetlistItem::getSongTitle)
        .containsExactly("A-1", "A-2", "A-3", "B-1");
    assertThat(onlyA).extracting(SetlistItem::getSongTitle).containsExactly("A-1", "A-2", "A-3");
  }

  @Test
  @DisplayName("직접 입력한 곡은 artist가 null로 저장되고 읽힌다")
  void artistIsNullable() {
    saveSong(teamA, "직접 쓴 곡", 1);
    em.clear();

    SetlistItem item =
        setlistItemRepository
            .findByConcertTeamIdInOrderByConcertTeamIdAscPlayOrderAsc(List.of(teamA))
            .get(0);

    assertThat(item.getArtist()).isNull();
    assertThat(item.getPlayOrder()).isEqualTo(1);
  }

  @Test
  @DisplayName("팀 id 목록이 비어 있어도 오류 없이 빈 결과다")
  void emptyTeamIdsReturnEmpty() {
    saveSong(teamA, "A-1", 1);

    assertThat(
            setlistItemRepository.findByConcertTeamIdInOrderByConcertTeamIdAscPlayOrderAsc(
                List.of()))
        .isEmpty();
  }

  @Test
  @DisplayName("V10은 FK와 인덱스를 만들고 UNIQUE는 만들지 않는다")
  void migrationCreatesForeignKeyAndIndexWithoutUnique() {
    assertThat(constraintCount("FOREIGN KEY", "fk_setlist_items_concert_team")).isEqualTo(1);
    assertThat(constraintCount("UNIQUE", null)).isZero();
    Number index =
        (Number)
            em.getEntityManager()
                .createNativeQuery(
                    "select count(distinct index_name) from information_schema.statistics"
                        + " where table_schema = database() and table_name = 'setlist_items'"
                        + " and index_name = 'idx_setlist_items_team_order'")
                .getSingleResult();
    assertThat(index.intValue()).isEqualTo(1);
  }

  private int constraintCount(String type, String name) {
    String sql =
        "select count(*) from information_schema.table_constraints"
            + " where table_schema = database() and table_name = 'setlist_items'"
            + " and constraint_type = '"
            + type
            + "'"
            + (name == null ? "" : " and constraint_name = '" + name + "'");
    return ((Number) em.getEntityManager().createNativeQuery(sql).getSingleResult()).intValue();
  }
}
