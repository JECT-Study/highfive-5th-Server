package com.ject.highfive.support;

import com.ject.highfive.global.security.LoginCheckResult;
import com.ject.highfive.global.security.LoginUserChecker;
import com.ject.highfive.global.security.SecurityConfig;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;

// @WebMvcTest용 보안 설정. 회원 저장소가 없는 슬라이스라 토큰의 회원은 모두 로그인할 수 있다고 본다
@TestConfiguration(proxyBeanMethods = false)
@Import(SecurityConfig.class)
public class WebMvcSecurityConfig {

  @Bean
  LoginUserChecker loginUserChecker() {
    return userId -> LoginCheckResult.allowed();
  }
}
