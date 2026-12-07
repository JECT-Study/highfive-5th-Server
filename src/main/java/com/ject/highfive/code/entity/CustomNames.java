package com.ject.highfive.code.entity;

import java.util.Collection;
import java.util.Objects;

// ETC·CUSTOM 직접 입력 값은 여러 행 중 한 행에만 있어, 값이 있는 첫 항목을 꺼낸다
public final class CustomNames {

  private CustomNames() {}

  public static String firstOf(Collection<String> customNames) {
    return customNames.stream().filter(Objects::nonNull).findFirst().orElse(null);
  }
}
