package com.ject.highfive.global.crypto;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

// 계좌번호 암호화 빈. JPA 슬라이스 테스트(@MySqlRepositoryTest)도 이 설정을 가져다 쓴다
@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(AccountCryptoProperties.class)
public class AccountCryptoConfig {

  @Bean
  AccountNumberCipher accountNumberCipher(AccountCryptoProperties properties) {
    return new AccountNumberCipher(properties.key());
  }

  @Bean
  AccountNumberConverter accountNumberConverter(AccountNumberCipher cipher) {
    return new AccountNumberConverter(cipher);
  }

  // Flyway가 SQL 마이그레이션과 함께 버전 순서대로 실행한다
  @Bean
  EncryptAccountNumbersMigration encryptAccountNumbersMigration(AccountNumberCipher cipher) {
    return new EncryptAccountNumbersMigration(cipher);
  }
}
