package com.ject.highfive.concert.entity;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.ject.highfive.band.repository.BandRepository;
import com.ject.highfive.concert.repository.ConcertRepository;
import com.ject.highfive.support.BandFixture;
import com.ject.highfive.support.MySqlRepositoryTest;
import jakarta.persistence.PersistenceException;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Collections;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.jpa.test.autoconfigure.TestEntityManager;

@MySqlRepositoryTest
class ConcertTest {

  @Autowired ConcertRepository concertRepository;
  @Autowired BandRepository bandRepository;
  @Autowired TestEntityManager em;

  private Long hostBandId;

  @BeforeEach
  void saveHostBand() {
    hostBandId = bandRepository.saveAndFlush(BandFixture.band()).getId();
  }

  private Concert newConcert(Genre... genres) {
    return Concert.builder()
        .hostBandId(hostBandId)
        .createdBy(1L)
        .title("겨울 합동공연")
        .recruitTeamCount(3)
        .performDate(LocalDate.of(2026, 12, 20))
        .region("SEOUL")
        .place("홍대 롤링홀")
        .address("서울 마포구 어울마당로 35")
        .latitude(new BigDecimal("37.5546123"))
        .longitude(new BigDecimal("126.9238456"))
        .rentalFee(500000)
        .genres(List.of(genres))
        .build();
  }

  @SuppressWarnings("unchecked")
  private List<String> genreRows(Long concertId) {
    return em.getEntityManager()
        .createNativeQuery(
            "select genre_code from concert_genres" + " where concert_id = ? order by genre_code")
        .setParameter(1, concertId)
        .getResultList();
  }

  private void flushAndClear() {
    em.flush();
    em.clear();
  }

  @SuppressWarnings("unchecked")
  private List<String> customNameRows(Long concertId) {
    return em.getEntityManager()
        .createNativeQuery(
            "select custom_name from concert_genres"
                + " where concert_id = ? and genre_code = 'ETC'")
        .setParameter(1, concertId)
        .getResultList();
  }

  private Concert newEtcConcert(String customName) {
    return Concert.builder()
        .hostBandId(hostBandId)
        .createdBy(1L)
        .title("겨울 합동공연")
        .recruitTeamCount(3)
        .genres(List.of(Genre.ROCK, Genre.ETC))
        .genreCustomName(customName)
        .build();
  }

  @Test
  @DisplayName("위도·경도를 소수 7자리까지 저장하고 다시 읽으면 값이 그대로 나온다")
  void coordinatesArePersisted() {
    Concert concert = concertRepository.save(newConcert(Genre.ROCK));
    flushAndClear();

    Concert found = concertRepository.findById(concert.getId()).orElseThrow();

    assertThat(found.getLatitude()).isEqualByComparingTo("37.5546123");
    assertThat(found.getLongitude()).isEqualByComparingTo("126.9238456");
  }

  @Test
  @DisplayName("ETC와 직접 입력 값을 저장하고 다시 읽으면 값이 그대로 나온다")
  void customGenreNameIsPersisted() {
    Concert concert = concertRepository.save(newEtcConcert("시티팝"));
    flushAndClear();

    Concert found = concertRepository.findById(concert.getId()).orElseThrow();

    assertThat(found.getGenreCustomName()).isEqualTo("시티팝");
    assertThat(customNameRows(concert.getId())).containsExactly("시티팝");
  }

  @Test
  @DisplayName("수정에서 ETC 값을 바꾸면 같은 행이 갱신되고, ETC를 빼면 행이 지워진다")
  void updatingAndRemovingEtc() {
    Concert concert = concertRepository.save(newEtcConcert("시티팝"));
    flushAndClear();

    Concert loaded = concertRepository.findById(concert.getId()).orElseThrow();
    loaded.changeGenres(List.of(Genre.ROCK, Genre.ETC), "뉴재즈");
    flushAndClear();
    assertThat(customNameRows(concert.getId())).containsExactly("뉴재즈");

    Concert again = concertRepository.findById(concert.getId()).orElseThrow();
    again.changeGenres(List.of(Genre.ROCK), null);
    flushAndClear();
    assertThat(genreRows(concert.getId())).containsExactly("ROCK");
  }

  @Test
  @DisplayName("공연을 저장하면 PREPARING 상태, 생성·수정 시각, 장르 행이 생긴다")
  void saveConcert() {
    Concert saved = concertRepository.saveAndFlush(newConcert(Genre.ROCK, Genre.INDIE));
    em.clear();

    Concert found = concertRepository.findById(saved.getId()).orElseThrow();
    assertThat(found.getStatus()).isEqualTo(ConcertStatus.PREPARING);
    assertThat(found.getCreatedAt()).isNotNull();
    assertThat(found.getUpdatedAt()).isNotNull();
    assertThat(found.getUpdatedBy()).isEqualTo(1L);
    assertThat(found.getDeletedAt()).isNull();
    assertThat(found.getGenres()).containsExactlyInAnyOrder(Genre.ROCK, Genre.INDIE);
    assertThat(genreRows(saved.getId())).containsExactly("INDIE", "ROCK");
  }

  @Test
  @DisplayName("장르 교체: 빠진 장르 행은 지워지고, 새 장르는 추가되고, 유지한 장르는 남는다")
  void changeGenres() {
    Concert concert = concertRepository.saveAndFlush(newConcert(Genre.ROCK, Genre.INDIE));
    Long concertId = concert.getId();

    concert.changeGenres(List.of(Genre.ROCK, Genre.METAL), null);
    flushAndClear();

    assertThat(genreRows(concertId)).containsExactly("METAL", "ROCK");
    assertThat(concertRepository.findById(concertId).orElseThrow().getGenres())
        .containsExactlyInAnyOrder(Genre.ROCK, Genre.METAL);
  }

  @Test
  @DisplayName("요청 장르에 중복이 있으면 행은 하나만 생긴다")
  void duplicateGenresInInputCreateOneRow() {
    Concert saved = concertRepository.saveAndFlush(newConcert(Genre.ROCK, Genre.ROCK));
    em.clear();

    assertThat(genreRows(saved.getId())).containsExactly("ROCK");
  }

  @Test
  @DisplayName("getGenres()로 받은 Set은 고칠 수 없다")
  void genresViewIsReadOnly() {
    Concert concert = newConcert(Genre.ROCK);

    assertThatThrownBy(() -> concert.getGenres().add(Genre.JAZZ))
        .isInstanceOf(UnsupportedOperationException.class);
  }

  @Test
  @DisplayName("같은 공연에 같은 장르 행을 직접 두 번 넣으면 PK 위반")
  void duplicateGenreRowViolatesPrimaryKey() {
    Concert concert = concertRepository.saveAndFlush(newConcert(Genre.ROCK));

    assertThatThrownBy(
            () ->
                em.getEntityManager()
                    .createNativeQuery(
                        "insert into concert_genres (concert_id, genre_code) values (?, 'ROCK')")
                    .setParameter(1, concert.getId())
                    .executeUpdate())
        .isInstanceOf(PersistenceException.class);
  }

  @Test
  @DisplayName("장르가 null이거나 비어 있으면 생성·교체 모두 거부하고 기존 장르는 그대로다")
  void emptyGenresRejected() {
    assertThatThrownBy(() -> newConcert()).isInstanceOf(IllegalArgumentException.class);

    Concert concert = newConcert(Genre.ROCK);
    assertThatThrownBy(() -> concert.changeGenres(List.of(), null))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> concert.changeGenres(null, null))
        .isInstanceOf(IllegalArgumentException.class);
    assertThat(concert.getGenres()).containsExactly(Genre.ROCK);
  }

  @Test
  @DisplayName("장르에 null 원소가 있으면 생성·교체 모두 거부하고 기존 장르는 그대로다")
  void nullElementInGenresRejected() {
    Concert concert = newConcert(Genre.ROCK);

    assertThatThrownBy(() -> concert.changeGenres(Collections.singletonList(null), null))
        .isInstanceOf(IllegalArgumentException.class);
    assertThat(concert.getGenres()).containsExactly(Genre.ROCK);
    assertThatThrownBy(
            () ->
                Concert.builder()
                    .hostBandId(hostBandId)
                    .createdBy(1L)
                    .title("제목")
                    .recruitTeamCount(3)
                    .genres(Collections.singletonList(null))
                    .build())
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  @DisplayName("DB에서 다시 읽어도 장르는 선언 순서로 나온다")
  void genresReloadInDeclarationOrder() {
    Concert saved = concertRepository.saveAndFlush(newConcert(Genre.ETC, Genre.ROCK, Genre.POP));
    em.clear();

    assertThat(concertRepository.findById(saved.getId()).orElseThrow().getGenres())
        .containsExactly(Genre.ROCK, Genre.POP, Genre.ETC);
  }

  @Test
  @DisplayName("새 공연은 버전 0으로 저장되고, 수정하면 1 오른다")
  void versionStartsAtZeroAndIncrementsOnUpdate() {
    Concert concert = concertRepository.saveAndFlush(newConcert(Genre.ROCK));
    assertThat(concert.getVersion()).isZero();

    concert.update(
        "봄 합동공연",
        List.of(Genre.ROCK),
        null,
        3,
        null,
        null,
        null,
        null,
        null,
        null,
        null,
        null,
        null,
        null,
        2L);
    concertRepository.flush();

    assertThat(concert.getVersion()).isEqualTo(1L);
  }

  @Test
  @DisplayName("장르 코드는 그대로이고 직접 입력 값만 바꿔도 버전이 오른다")
  void customNameOnlyChangeIncrementsVersion() {
    Concert concert = concertRepository.save(newEtcConcert("시티팝"));
    flushAndClear();
    Concert loaded = concertRepository.findById(concert.getId()).orElseThrow();
    Long before = loaded.getVersion();

    loaded.changeGenres(List.of(Genre.ROCK, Genre.ETC), "뉴재즈");
    concertRepository.flush();

    assertThat(loaded.getVersion()).isEqualTo(before + 1);
    assertThat(customNameRows(concert.getId())).containsExactly("뉴재즈");
  }

  @Test
  @DisplayName("같은 값으로 다시 저장하면 버전이 오르지 않는다")
  void sameCustomNameKeepsVersion() {
    Concert concert = concertRepository.save(newEtcConcert("시티팝"));
    flushAndClear();
    Concert loaded = concertRepository.findById(concert.getId()).orElseThrow();
    Long before = loaded.getVersion();

    loaded.changeGenres(List.of(Genre.ROCK, Genre.ETC), "시티팝");
    concertRepository.flush();

    assertThat(loaded.getVersion()).isEqualTo(before);
  }

  @Test
  @DisplayName("장르만 바꿔도 버전이 오른다")
  void genreOnlyChangeIncrementsVersion() {
    Concert concert = concertRepository.saveAndFlush(newConcert(Genre.ROCK));

    concert.changeGenres(List.of(Genre.JAZZ), null);
    concertRepository.flush();

    assertThat(concert.getVersion()).isEqualTo(1L);
  }

  @Test
  @DisplayName("포스터 주소는 poster_image_url 컬럼에 저장된다")
  void posterImageUrlPersisted() {
    Concert saved =
        concertRepository.saveAndFlush(
            Concert.builder()
                .hostBandId(hostBandId)
                .createdBy(1L)
                .title("겨울 합동공연")
                .recruitTeamCount(3)
                .posterImageUrl("https://cdn.example.com/posters/1.jpg")
                .genres(List.of(Genre.ROCK))
                .build());
    em.clear();

    assertThat(concertRepository.findById(saved.getId()).orElseThrow().getPosterImageUrl())
        .isEqualTo("https://cdn.example.com/posters/1.jpg");
    assertThat(
            em.getEntityManager()
                .createNativeQuery("select poster_image_url from concerts where id = ?")
                .setParameter(1, saved.getId())
                .getSingleResult())
        .isEqualTo("https://cdn.example.com/posters/1.jpg");
  }
}
