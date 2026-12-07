package com.ject.highfive.support;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.jpa.test.autoconfigure.TestEntityManager;

@MySqlRepositoryTest
class MySqlRepositoryTestSetupTest {

  @Autowired TestEntityManager em;

  @Test
  @DisplayName("Repository 테스트는 MySQL 8.4 컨테이너에서 돈다")
  void runsOnMySql() {
    Object version = em.getEntityManager().createNativeQuery("select version()").getSingleResult();
    assertThat(version.toString()).startsWith("8.4");
  }

  @Test
  @DisplayName("테이블은 Flyway 마이그레이션으로 만들어진다 (엔티티 검증은 컨텍스트가 뜰 때 validate가 한다)")
  void schemaIsCreatedByFlyway() {
    List<String> applied =
        em
            .getEntityManager()
            .createNativeQuery(
                "select version from flyway_schema_history"
                    + " where success = 1 order by installed_rank")
            .getResultList()
            .stream()
            .map(String::valueOf)
            .toList();
    assertThat(applied).contains("1");
  }

  @Test
  @DisplayName("concert_genres는 id PK와 UNIQUE(concert_id, genre_code), custom_name 컬럼을 가진다")
  @SuppressWarnings("unchecked")
  void concertGenresHasIdPkUniqueAndCustomName() {
    List<Object[]> columns =
        em.getEntityManager()
            .createNativeQuery(
                "select column_name, column_key from information_schema.columns"
                    + " where table_schema = database() and table_name = 'concert_genres'")
            .getResultList();
    assertThat(columns)
        .extracting(c -> c[0].toString().toLowerCase() + ":" + c[1])
        .contains("id:PRI", "custom_name:");
    List<Object> uniques =
        em.getEntityManager()
            .createNativeQuery(
                "select index_name from information_schema.statistics"
                    + " where table_schema = database() and table_name = 'concert_genres'"
                    + " and non_unique = 0")
            .getResultList();
    assertThat(uniques.stream().map(String::valueOf).toList())
        .contains("uk_concert_genres_concert_genre");
  }
}
