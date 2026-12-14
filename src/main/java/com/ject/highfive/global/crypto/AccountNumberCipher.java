package com.ject.highfive.global.crypto;

import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.Optional;
import javax.crypto.Cipher;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;

// 티켓 페이지 계좌번호를 AES-256-GCM으로 암·복호화한다. 형식은 AppleTokenEncryptor와 같다:
// Base64(12바이트 무작위 IV + 암호문 + 16바이트 GCM 인증 태그).
// 애플 토큰과 달리 키가 없으면 앱이 뜨지 않는다 (계좌번호를 원문으로 저장하지 않기 위해)
public class AccountNumberCipher {

  private static final String ALGORITHM = "AES";
  private static final String TRANSFORMATION = "AES/GCM/NoPadding";
  private static final int KEY_LENGTH_BYTES = 32;
  private static final int IV_LENGTH_BYTES = 12;
  private static final int TAG_LENGTH_BITS = 128;
  private static final int TAG_LENGTH_BYTES = TAG_LENGTH_BITS / 8;

  private final SecretKey secretKey;
  private final SecureRandom secureRandom = new SecureRandom();

  public AccountNumberCipher(String base64Key) {
    this.secretKey = parseKey(base64Key);
  }

  public String encrypt(String plaintext) {
    try {
      byte[] iv = new byte[IV_LENGTH_BYTES];
      secureRandom.nextBytes(iv);
      Cipher cipher = Cipher.getInstance(TRANSFORMATION);
      cipher.init(Cipher.ENCRYPT_MODE, secretKey, new GCMParameterSpec(TAG_LENGTH_BITS, iv));
      byte[] ciphertext = cipher.doFinal(plaintext.getBytes(StandardCharsets.UTF_8));
      byte[] combined = new byte[IV_LENGTH_BYTES + ciphertext.length];
      System.arraycopy(iv, 0, combined, 0, IV_LENGTH_BYTES);
      System.arraycopy(ciphertext, 0, combined, IV_LENGTH_BYTES, ciphertext.length);
      return Base64.getEncoder().encodeToString(combined);
    } catch (GeneralSecurityException e) {
      throw new IllegalStateException("계좌번호 암호화에 실패했습니다.", e);
    }
  }

  // 키가 바뀌었거나 데이터가 깨졌으면 원문을 내보내지 않고 실패시킨다
  public String decrypt(String encrypted) {
    return tryDecrypt(encrypted).orElseThrow(() -> new IllegalStateException("계좌번호 복호화에 실패했습니다."));
  }

  // 원문으로 남아 있는 값인지 가릴 때 쓴다 (GCM 인증 태그가 맞아야만 풀린다)
  public boolean isEncrypted(String value) {
    return tryDecrypt(value).isPresent();
  }

  private Optional<String> tryDecrypt(String encrypted) {
    if (encrypted == null || encrypted.isBlank()) {
      return Optional.empty();
    }
    try {
      byte[] combined = Base64.getDecoder().decode(encrypted);
      if (combined.length < IV_LENGTH_BYTES + TAG_LENGTH_BYTES) {
        return Optional.empty();
      }
      Cipher cipher = Cipher.getInstance(TRANSFORMATION);
      cipher.init(
          Cipher.DECRYPT_MODE,
          secretKey,
          new GCMParameterSpec(TAG_LENGTH_BITS, combined, 0, IV_LENGTH_BYTES));
      byte[] plain = cipher.doFinal(combined, IV_LENGTH_BYTES, combined.length - IV_LENGTH_BYTES);
      return Optional.of(new String(plain, StandardCharsets.UTF_8));
    } catch (GeneralSecurityException | IllegalArgumentException e) {
      return Optional.empty();
    }
  }

  private static SecretKey parseKey(String base64Key) {
    if (base64Key == null || base64Key.isBlank()) {
      throw new IllegalStateException(
          "account.crypto.key(ACCOUNT_ENCRYPTION_KEY)가 없습니다. openssl rand -base64 32로 만들어 넣어 주세요.");
    }
    byte[] decoded;
    try {
      decoded = Base64.getDecoder().decode(base64Key.strip());
    } catch (IllegalArgumentException e) {
      throw new IllegalStateException(
          "account.crypto.key(ACCOUNT_ENCRYPTION_KEY)가 올바른 Base64가 아닙니다.", e);
    }
    if (decoded.length != KEY_LENGTH_BYTES) {
      throw new IllegalStateException(
          "account.crypto.key(ACCOUNT_ENCRYPTION_KEY)는 32바이트(256비트)여야 합니다.");
    }
    return new SecretKeySpec(decoded, ALGORITHM);
  }
}
