package com.ject.highfive.global.crypto;

import jakarta.persistence.AttributeConverter;
import jakarta.persistence.Converter;
import lombok.RequiredArgsConstructor;

// TicketPage.accountNumber를 저장할 때 암호화하고 읽을 때 푼다.
// Spring이 Hibernate에 빈 컨테이너를 연결해 두어 생성자로 Cipher를 받는다
@Converter
@RequiredArgsConstructor
public class AccountNumberConverter implements AttributeConverter<String, String> {

  private final AccountNumberCipher cipher;

  @Override
  public String convertToDatabaseColumn(String attribute) {
    return attribute == null ? null : cipher.encrypt(attribute);
  }

  @Override
  public String convertToEntityAttribute(String dbData) {
    return dbData == null ? null : cipher.decrypt(dbData);
  }
}
