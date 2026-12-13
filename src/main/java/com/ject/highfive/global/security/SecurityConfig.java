package com.ject.highfive.global.security;

import com.ject.highfive.global.exception.AuthErrorCode;
import com.ject.highfive.global.exception.ErrorCode;
import com.ject.highfive.global.security.jwt.JwtProperties;
import com.ject.highfive.global.security.jwt.JwtTokenProvider;
import jakarta.servlet.http.HttpServletRequest;
import java.time.Clock;
import java.time.Duration;
import java.util.List;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;
import tools.jackson.databind.json.JsonMapper;

// Security는 로그인 여부(401)만 판단한다. 밴드·공연별 역할(403 AUTH_005)은 서비스 계층에서 확인한다.
// 컨트롤러는 @AuthenticationPrincipal Long userId로 로그인 사용자를 받는다.
// JWT 관련 빈을 여기서 직접 만든다. 회원 상태 확인(LoginUserChecker)은 user 도메인 빈이라
// @WebMvcTest에서는 테스트용 WebMvcSecurityConfig가 대신 넣어 준다
@Configuration
@EnableConfigurationProperties({JwtProperties.class, CorsProperties.class})
public class SecurityConfig {

  private static final String[] PUBLIC_PATHS = {
    "/api/v1/auth/login/**",
    "/api/v1/auth/refresh",
    "/api/v1/public/**",
    "/swagger-ui.html",
    "/swagger-ui/**",
    "/v3/api-docs/**",
    // 배포 헬스 체크용 (actuator는 JECT-242에서 추가)
    "/actuator/health",
    "/error",
    // WebSocket 핸드셰이크. 인증은 STOMP CONNECT에서 한다 (StompAuthChannelInterceptor)
    "/ws",
  };

  @Bean
  public JwtTokenProvider jwtTokenProvider(JwtProperties jwtProperties) {
    return new JwtTokenProvider(jwtProperties, Clock.systemUTC());
  }

  @Bean
  public SecurityFilterChain securityFilterChain(
      HttpSecurity http,
      JwtTokenProvider jwtTokenProvider,
      LoginUserChecker loginUserChecker,
      JsonMapper jsonMapper,
      CorsProperties corsProperties)
      throws Exception {
    SecurityErrorResponseWriter errorWriter = new SecurityErrorResponseWriter(jsonMapper);
    http.csrf(AbstractHttpConfigurer::disable)
        .formLogin(AbstractHttpConfigurer::disable)
        .httpBasic(AbstractHttpConfigurer::disable)
        .logout(AbstractHttpConfigurer::disable)
        .sessionManagement(
            session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
        .authorizeHttpRequests(
            auth -> auth.requestMatchers(PUBLIC_PATHS).permitAll().anyRequest().authenticated())
        .exceptionHandling(
            exception ->
                exception
                    .authenticationEntryPoint(
                        (request, response, e) ->
                            errorWriter.write(
                                response,
                                authenticationErrorOf(request),
                                authenticationErrorDataOf(request)))
                    .accessDeniedHandler(
                        (request, response, e) ->
                            errorWriter.write(response, AuthErrorCode.FORBIDDEN)))
        .addFilterBefore(
            new JwtAuthenticationFilter(jwtTokenProvider, loginUserChecker),
            UsernamePasswordAuthenticationFilter.class);
    // 허용 출처가 없으면 CORS 필터를 두지 않아 지금까지와 똑같이 동작한다
    if (!corsProperties.allowedOriginPatterns().isEmpty()) {
      http.cors(cors -> cors.configurationSource(corsConfigurationSource(corsProperties)));
    }
    return http.build();
  }

  // 웹 클라이언트(관객용 웹 등)용. 토큰은 Authorization 헤더로 보내므로 쿠키(credentials)는 허용하지 않는다.
  // 사전 요청(OPTIONS)은 Security 인증보다 먼저 CORS 필터가 응답한다
  private CorsConfigurationSource corsConfigurationSource(CorsProperties corsProperties) {
    CorsConfiguration configuration = new CorsConfiguration();
    configuration.setAllowedOriginPatterns(corsProperties.allowedOriginPatterns());
    configuration.setAllowedMethods(List.of("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS"));
    configuration.setAllowedHeaders(List.of("Authorization", "Content-Type"));
    configuration.setAllowCredentials(false);
    configuration.setMaxAge(Duration.ofHours(1));
    UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
    source.registerCorsConfiguration("/api/**", configuration);
    return source;
  }

  // 필터가 남긴 오류(만료 AUTH_002, 잘못된 토큰 AUTH_003, 탈퇴·미존재 AUTH_004, 이용 제한 AUTH_010)가 없으면
  // 토큰을 안 보낸 것(AUTH_001)
  private ErrorCode authenticationErrorOf(HttpServletRequest request) {
    Object error = request.getAttribute(JwtAuthenticationFilter.AUTH_ERROR_ATTRIBUTE);
    return error instanceof ErrorCode errorCode ? errorCode : AuthErrorCode.TOKEN_MISSING;
  }

  private Object authenticationErrorDataOf(HttpServletRequest request) {
    return request.getAttribute(JwtAuthenticationFilter.AUTH_ERROR_DATA_ATTRIBUTE);
  }
}
