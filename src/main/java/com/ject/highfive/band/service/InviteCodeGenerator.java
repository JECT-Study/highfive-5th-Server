package com.ject.highfive.band.service;

import com.ject.highfive.band.entity.Band;
import java.security.SecureRandom;
import org.springframework.stereotype.Component;

// 방 코드: 영문 대문자+숫자 4자리 (결정 #23). 손으로 옮겨 적을 때 헷갈리는 0·O·1·I는 뺀다 (32자 → 약 100만 가지)
@Component
public class InviteCodeGenerator {

  private static final char[] ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789".toCharArray();

  private final SecureRandom random = new SecureRandom();

  public String generate() {
    char[] code = new char[Band.INVITE_CODE_LENGTH];
    for (int i = 0; i < code.length; i++) {
      code[i] = ALPHABET[random.nextInt(ALPHABET.length)];
    }
    return new String(code);
  }
}
