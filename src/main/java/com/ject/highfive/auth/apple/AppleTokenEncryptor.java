package com.ject.highfive.auth.apple;

import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.Optional;
import javax.crypto.Cipher;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

// DB에 저장하는 애플 refresh token을 AES-256-GCM으로 암·복호화한다.
// 저장 형식: Base64(12바이트 무작위 IV + 암호문 + 16바이트 GCM 인증 태그)
@Slf4j
@Component
public class AppleTokenEncryptor {

  private static final String ALGORITHM = "AES";
  private static final String TRANSFORMATION = "AES/GCM/NoPadding";
  private static final int KEY_LENGTH_BYTES = 32;
  private static final int IV_LENGTH_BYTES = 12;
  private static final int TAG_LENGTH_BITS = 128;
  private static final int TAG_LENGTH_BYTES = TAG_LENGTH_BITS / 8;

  private final SecretKey secretKey;
  private final SecureRandom secureRandom = new SecureRandom();

  public AppleTokenEncryptor(AppleOauthProperties properties) {
    this.secretKey = parseKey(properties.tokenEncryptionKey());
  }

  public boolean isEnabled() {
    return secretKey != null;
  }

  public String encrypt(String plaintext) {
    if (secretKey == null || plaintext == null || plaintext.isBlank()) {
      return null;
    }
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
      throw new IllegalStateException("애플 refresh token 암호화에 실패했습니다.", e);
    }
  }

  public Optional<String> decrypt(String encrypted) {
    if (secretKey == null || encrypted == null || encrypted.isBlank()) {
      return Optional.empty();
    }
    try {
      byte[] combined = Base64.getDecoder().decode(encrypted);
      if (combined.length < IV_LENGTH_BYTES + TAG_LENGTH_BYTES) {
        log.warn("저장된 애플 refresh token 암호문 길이가 올바르지 않습니다.");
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
      log.warn("애플 refresh token 복호화에 실패했습니다.");
      return Optional.empty();
    }
  }

  private static SecretKey parseKey(String base64Key) {
    if (base64Key == null || base64Key.isBlank()) {
      return null;
    }
    byte[] decoded;
    try {
      decoded = Base64.getDecoder().decode(base64Key.strip());
    } catch (IllegalArgumentException e) {
      throw new IllegalStateException(
          "apple.oauth.token-encryption-key(APPLE_TOKEN_ENCRYPTION_KEY)가 올바른 Base64가 아닙니다.", e);
    }
    if (decoded.length != KEY_LENGTH_BYTES) {
      throw new IllegalStateException(
          "apple.oauth.token-encryption-key(APPLE_TOKEN_ENCRYPTION_KEY)는 32바이트(256비트)여야 합니다.");
    }
    return new SecretKeySpec(decoded, ALGORITHM);
  }
}
