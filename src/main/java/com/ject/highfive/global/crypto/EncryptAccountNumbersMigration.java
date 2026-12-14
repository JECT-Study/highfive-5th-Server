package com.ject.highfive.global.crypto;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.Statement;
import org.flywaydb.core.api.MigrationVersion;
import org.flywaydb.core.api.migration.Context;
import org.flywaydb.core.api.migration.JavaMigration;

// V47.1: 원문으로 저장돼 있던 계좌번호를 암호화한다.
// 이미 암호문인 값(복호화되는 값)은 건너뛰어 다시 돌려도 안전하다.
// BaseJavaMigration은 생성자에서 클래스 이름(V47_1__...)으로 버전을 읽어 checkstyle 이름 규칙과 맞지 않으므로,
// JavaMigration을 직접 구현해 버전을 지정한다.
// db/migration/V47__encrypt_account_numbers.sql이 이 버전 자리를 표시한다.
// 이미 실행된 마이그레이션이라 지우지 않는다 (지우면 Flyway 검증에 걸려 앱이 뜨지 않는다)
public class EncryptAccountNumbersMigration implements JavaMigration {

  private static final MigrationVersion VERSION = MigrationVersion.fromVersion("47.1");

  private final AccountNumberCipher cipher;

  public EncryptAccountNumbersMigration(AccountNumberCipher cipher) {
    this.cipher = cipher;
  }

  @Override
  public MigrationVersion getVersion() {
    return VERSION;
  }

  @Override
  public String getDescription() {
    return "encrypt account numbers";
  }

  // 체크섬을 두지 않는다 (Java 마이그레이션은 Flyway가 내용 변경을 검사하지 않는다)
  @Override
  public Integer getChecksum() {
    return null;
  }

  @Override
  public boolean canExecuteInTransaction() {
    return true;
  }

  @Override
  public void migrate(Context context) throws Exception {
    Connection connection = context.getConnection();
    try (Statement select = connection.createStatement();
        ResultSet rows = select.executeQuery("select id, account_number from ticket_pages");
        PreparedStatement update =
            connection.prepareStatement(
                "update ticket_pages set account_number = ? where id = ?")) {
      while (rows.next()) {
        String value = rows.getString("account_number");
        if (cipher.isEncrypted(value)) {
          continue;
        }
        update.setString(1, cipher.encrypt(value));
        update.setLong(2, rows.getLong("id"));
        update.addBatch();
      }
      update.executeBatch();
    }
  }
}
