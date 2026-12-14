package com.ject.highfive.global.migration;

import static org.assertj.core.api.Assertions.assertThat;

import com.ject.highfive.global.crypto.AccountNumberCipher;
import com.ject.highfive.global.crypto.EncryptAccountNumbersMigration;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.testcontainers.mysql.MySQLContainer;

// 운영처럼 계좌번호가 원문으로 저장된 상태에서 47.1이 암호화하는지 본다.
// 공유 컨테이너는 빈 테이블에서 마이그레이션을 끝까지 적용하므로 컨테이너를 따로 띄운다
class EncryptAccountNumbersMigrationTest {

  private static final MySQLContainer MYSQL = new MySQLContainer("mysql:8.4");
  private static final AccountNumberCipher CIPHER =
      new AccountNumberCipher("aGlnaGZpdmUtdGVzdC1hY2NvdW50LWNyeXB0by1rZXk=");
  private static final String ALREADY_ENCRYPTED = CIPHER.encrypt("333-333-333333");

  @BeforeAll
  static void migrateWithPlaintextRows() throws SQLException {
    MYSQL.start();
    Flyway.configure()
        .dataSource(MYSQL.getJdbcUrl(), MYSQL.getUsername(), MYSQL.getPassword())
        .target("46")
        .load()
        .migrate();
    try (Connection conn = connect()) {
      try (Statement st = conn.createStatement()) {
        // 계좌번호만 보므로 페이지가 가리키는 공연은 만들지 않는다
        st.execute("set foreign_key_checks = 0");
      }
      insertPage(conn, 1, "111-111-111111");
      insertPage(conn, 2, "(파기됨)");
      insertPage(conn, 3, ALREADY_ENCRYPTED);
    }
    Flyway.configure()
        .dataSource(MYSQL.getJdbcUrl(), MYSQL.getUsername(), MYSQL.getPassword())
        .javaMigrations(new EncryptAccountNumbersMigration(CIPHER))
        .target("47.1")
        .load()
        .migrate();
  }

  @AfterAll
  static void stop() {
    MYSQL.stop();
  }

  private static Connection connect() throws SQLException {
    return DriverManager.getConnection(
        MYSQL.getJdbcUrl(), MYSQL.getUsername(), MYSQL.getPassword());
  }

  private static void insertPage(Connection conn, long id, String accountNumber)
      throws SQLException {
    try (PreparedStatement ps =
        conn.prepareStatement(
            "insert into ticket_pages (id, concert_id, slug, status, sales_limit, bank_name,"
                + " account_number, account_holder, concert_snapshot, account_owner_user_id,"
                + " created_by, created_at, updated_at)"
                + " values (?, 1, ?, 'SELLING', 100, '국민은행', ?, '홍길동', '{}', 1, 1,"
                + " now(), now())")) {
      ps.setLong(1, id);
      ps.setString(2, "slug" + id);
      ps.setString(3, accountNumber);
      ps.executeUpdate();
    }
  }

  private static String accountNumber(long id) throws SQLException {
    try (Connection conn = connect();
        PreparedStatement ps =
            conn.prepareStatement("select account_number from ticket_pages where id = ?")) {
      ps.setLong(1, id);
      try (ResultSet rs = ps.executeQuery()) {
        rs.next();
        return rs.getString(1);
      }
    }
  }

  @Test
  @DisplayName("원문 계좌번호는 암호화되고, 풀면 원래 값이다")
  void encryptsPlaintext() throws SQLException {
    String stored = accountNumber(1);

    assertThat(stored).isNotEqualTo("111-111-111111");
    assertThat(CIPHER.decrypt(stored)).isEqualTo("111-111-111111");
  }

  @Test
  @DisplayName("파기된 값 (파기됨)도 암호화된다")
  void encryptsPurgedValue() throws SQLException {
    assertThat(CIPHER.decrypt(accountNumber(2))).isEqualTo("(파기됨)");
  }

  @Test
  @DisplayName("이미 암호문인 값은 건드리지 않는다")
  void skipsAlreadyEncrypted() throws SQLException {
    assertThat(accountNumber(3)).isEqualTo(ALREADY_ENCRYPTED);
  }

  @Test
  @DisplayName("Flyway 기록에 47(자리 표시)과 47.1이 모두 남는다")
  void recordsBothVersions() throws SQLException {
    try (Connection conn = connect();
        Statement st = conn.createStatement();
        ResultSet rs =
            st.executeQuery(
                "select count(*) from flyway_schema_history"
                    + " where version in ('47', '47.1') and success = 1")) {
      rs.next();
      assertThat(rs.getInt(1)).isEqualTo(2);
    }
  }
}
