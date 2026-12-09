package com.ject.highfive.upload.validation;

import java.util.regex.Pattern;

// 업로드 URL 발급 API가 만드는 키에 쓰는 글자만 받는다 (영문·숫자·.·_·-·/).
// 쿼리(?)·조각(#)·퍼센트 인코딩·역슬래시·상위 경로(..)·빈 경로(//)가 섞인 값은 막는다
final class UploadKeys {

  private static final Pattern KEY_CHARS = Pattern.compile("[A-Za-z0-9._/-]+");

  private UploadKeys() {}

  static boolean isSafe(String key) {
    return KEY_CHARS.matcher(key).matches()
        && !key.contains("..")
        && !key.contains("//")
        && !key.startsWith("/")
        && !key.endsWith("/");
  }
}
