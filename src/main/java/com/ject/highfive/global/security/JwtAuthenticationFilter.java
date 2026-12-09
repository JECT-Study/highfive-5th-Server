package com.ject.highfive.global.security;

import com.ject.highfive.global.exception.AuthErrorCode;
import com.ject.highfive.global.exception.BusinessException;
import com.ject.highfive.global.security.jwt.JwtTokenProvider;
import com.ject.highfive.global.security.jwt.TokenType;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

// Authorization: Bearer {액세스 토큰}을 검증해 principal이 userId(Long)인 인증 정보를 만든다.
// 토큰이 잘못돼도 여기서 막지 않고 오류 코드만 남긴다. 공개 API는 그대로 처리하고,
// 로그인이 필요한 API에서만 진입점(SecurityConfig)이 그 코드로 401·403을 내려준다.
// 토큰이 맞아도 탈퇴·미존재 회원은 AUTH_004(401), 이용 제한 회원은 AUTH_010(403 + 안내 data)으로 남긴다
// (단 POST /api/v1/auth/logout은 제한 회원의 로그아웃 버튼을 위해 허용한다)
@RequiredArgsConstructor
public class JwtAuthenticationFilter extends OncePerRequestFilter {

  public static final String AUTH_ERROR_ATTRIBUTE =
      JwtAuthenticationFilter.class.getName() + ".error";
  public static final String AUTH_ERROR_DATA_ATTRIBUTE =
      JwtAuthenticationFilter.class.getName() + ".errorData";

  private static final String BEARER_PREFIX = "Bearer ";
  private static final String LOGOUT_PATH = "/api/v1/auth/logout";

  private final JwtTokenProvider jwtTokenProvider;
  private final LoginUserChecker loginUserChecker;

  @Override
  protected void doFilterInternal(
      HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
      throws ServletException, IOException {
    String header = request.getHeader(HttpHeaders.AUTHORIZATION);
    if (header != null) {
      try {
        Long userId = jwtTokenProvider.parse(extractToken(header), TokenType.ACCESS);
        LoginCheckResult checkResult = loginUserChecker.check(userId);
        if (checkResult.isUnavailable()) {
          throw new BusinessException(AuthErrorCode.REFRESH_TOKEN_INVALID);
        }
        if (checkResult.isRestricted() && !isLogoutRequest(request)) {
          request.setAttribute(AUTH_ERROR_ATTRIBUTE, AuthErrorCode.USER_RESTRICTED);
          request.setAttribute(AUTH_ERROR_DATA_ATTRIBUTE, checkResult.restrictionInfo());
        } else {
          SecurityContext context = SecurityContextHolder.createEmptyContext();
          context.setAuthentication(
              UsernamePasswordAuthenticationToken.authenticated(userId, null, List.of()));
          SecurityContextHolder.setContext(context);
        }
      } catch (BusinessException e) {
        request.setAttribute(AUTH_ERROR_ATTRIBUTE, e.getErrorCode());
      }
    }
    filterChain.doFilter(request, response);
  }

  private static boolean isLogoutRequest(HttpServletRequest request) {
    if (!HttpMethod.POST.matches(request.getMethod())) {
      return false;
    }
    String uri = request.getRequestURI();
    String contextPath = request.getContextPath();
    String path =
        contextPath != null && !contextPath.isEmpty() && uri.startsWith(contextPath)
            ? uri.substring(contextPath.length())
            : uri;
    return LOGOUT_PATH.equals(path);
  }

  private String extractToken(String header) {
    // 인증 스킴 이름은 대소문자를 구분하지 않는다 (RFC 9110)
    if (!header.regionMatches(true, 0, BEARER_PREFIX, 0, BEARER_PREFIX.length())) {
      throw new BusinessException(AuthErrorCode.INVALID_TOKEN);
    }
    String token = header.substring(BEARER_PREFIX.length()).trim();
    if (token.isEmpty()) {
      throw new BusinessException(AuthErrorCode.INVALID_TOKEN);
    }
    return token;
  }
}
