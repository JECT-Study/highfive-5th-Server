package com.ject.highfive.global.migration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.testcontainers.mysql.MySQLContainer;

// 운영처럼 장르 행이 이미 있는 상태에서 V26이 깨지지 않는지 본다.
// 공유 컨테이너는 마이그레이션을 한 번에 끝까지 적용해 빈 테이블만 볼 수 있어, 이 테스트는 컨테이너를 따로 띄운다
class V26ConcertGenresMigrationTest {

  private static final MySQLContainer MYSQL = new MySQLContainer("mysql:8.4");

  @BeforeAll
  static void migrateWithExistingRows() throws SQLException {
    MYSQL.start();
    flyway("25").migrate();
    try (Connection conn = connect();
        Statement st = conn.createStatement()) {
      // 이 테스트는 장르 행만 보므로 공연이 가리키는 밴드는 만들지 않는다
      st.execute("set foreign_key_checks = 0");
      st.execute(
          "insert into concerts (id, host_band_id, created_by, updated_by, version, title,"
              + " recruit_team_count, status, created_at, updated_at) values"
              + " (1, 1, 1, 1, 0, '겨울 합동공연', 3, 'PREPARING', now(), now()),"
              + " (2, 1, 1, 1, 0, '봄 합동공연', 3, 'PREPARING', now(), now())");
      st.execute(
          "insert into concert_genres (concert_id, genre_code) values"
              + " (1, 'ROCK'), (1, 'ETC'), (2, 'JAZZ')");
    }
    flyway("26").migrate();
  }

  @AfterAll
  static void stop() {
    MYSQL.stop();
  }

  private static Flyway flyway(String target) {
    return Flyway.configure()
        .dataSource(MYSQL.getJdbcUrl(), MYSQL.getUsername(), MYSQL.getPassword())
        .target(target)
        .load();
  }

  private static Connection connect() throws SQLException {
    return DriverManager.getConnection(
        MYSQL.getJdbcUrl(), MYSQL.getUsername(), MYSQL.getPassword());
  }

  private static List<String> query(String sql) throws SQLException {
    List<String> rows = new ArrayList<>();
    try (Connection conn = connect();
        Statement st = conn.createStatement();
        ResultSet rs = st.executeQuery(sql)) {
      while (rs.next()) {
        rows.add(rs.getString(1));
      }
    }
    return rows;
  }

  private static void execute(String sql) throws SQLException {
    try (Connection conn = connect();
        Statement st = conn.createStatement()) {
      st.execute(sql);
    }
  }

  @Test
  @DisplayName("기존 장르 행은 그대로 남고 모두 id를 받으며, 직접 입력 값은 NULL이다")
  void existingRowsSurvive() throws SQLException {
    assertThat(query("select concat(concert_id, ':', genre_code) from concert_genres order by id"))
        .containsExactlyInAnyOrder("1:ROCK", "1:ETC", "2:JAZZ");
    assertThat(query("select count(distinct id) from concert_genres")).containsExactly("3");
    assertThat(query("select count(*) from concert_genres where custom_name is not null"))
        .containsExactly("0");
  }

  @Test
  @DisplayName("같은 공연에 같은 장르를 두 번 넣을 수 없다")
  void duplicateGenreRejected() {
    assertThatThrownBy(
            () -> execute("insert into concert_genres (concert_id, genre_code) values (1, 'ROCK')"))
        .isInstanceOf(SQLException.class)
        .hasMessageContaining("uk_concert_genres_concert_genre");
  }

  @Test
  @DisplayName("공연 FK는 그대로여서 없는 공연의 장르는 넣을 수 없다")
  void foreignKeyStillEnforced() {
    assertThatThrownBy(
            () ->
                execute("insert into concert_genres (concert_id, genre_code) values (999, 'ROCK')"))
        .isInstanceOf(SQLException.class)
        .hasMessageContaining("fk_concert_genres_concert");
  }

  @Test
  @DisplayName("ETC 행에 직접 입력 값을 저장할 수 있고, 10자까지 들어간다")
  void customNameStorable() throws SQLException {
    execute(
        "update concert_genres set custom_name = '가나다라마바사아자차'"
            + " where concert_id = 1 and genre_code = 'ETC'");

    assertThat(
            query(
                "select custom_name from concert_genres"
                    + " where concert_id = 1 and genre_code = 'ETC'"))
        .containsExactly("가나다라마바사아자차");
  }
}
