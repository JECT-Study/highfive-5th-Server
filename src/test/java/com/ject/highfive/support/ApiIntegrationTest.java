package com.ject.highfive.support;

import com.ject.highfive.auth.apple.AppleTokenClient;
import com.ject.highfive.auth.apple.AppleTokenEncryptor;
import com.ject.highfive.auth.oidc.OidcTokenVerifier;
import com.ject.highfive.auth.repository.RefreshTokenRepository;
import com.ject.highfive.notification.service.PushSender;
import com.ject.highfive.report.mail.ReportMailSender;
import com.ject.highfive.upload.service.UserProfileImageCleaner;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

// H2로 전체 흐름을 확인하는 통합 테스트용. 이 어노테이션을 쓰는 테스트끼리 Spring 컨텍스트 하나를 공유한다.
// 테스트 클래스에 @MockitoBean이나 설정값을 더하면 컨텍스트를 새로 띄워 느려진다.
// 그래서 테스트 환경에 없는 외부 연동(Redis·소셜·S3·푸시·메일)은 여기서 한꺼번에 가짜로 바꾸고,
// 테스트는 @Autowired로 받아 쓴다. 가짜의 설정과 호출 기록은 테스트마다 초기화된다.
// DB도 함께 쓰므로 다른 테스트와 겹치지 않는 데이터를 만든다
@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
@SpringBootTest
@AutoConfigureMockMvc
@MockitoBean(
    types = {
      RefreshTokenRepository.class,
      OidcTokenVerifier.class,
      AppleTokenClient.class,
      AppleTokenEncryptor.class,
      UserProfileImageCleaner.class,
      PushSender.class,
      ReportMailSender.class
    })
public @interface ApiIntegrationTest {}
