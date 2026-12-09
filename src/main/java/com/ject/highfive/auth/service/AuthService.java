package com.ject.highfive.auth.service;

import com.ject.highfive.auth.dto.TokenResponse;
import com.ject.highfive.auth.repository.RefreshTokenRepository;
import com.ject.highfive.auth.repository.RefreshTokenRepository.RotateResult;
import com.ject.highfive.global.exception.AuthErrorCode;
import com.ject.highfive.global.exception.BusinessException;
import com.ject.highfive.global.exception.UserRestrictedException;
import com.ject.highfive.global.security.LoginCheckResult;
import com.ject.highfive.global.security.LoginUserChecker;
import com.ject.highfive.global.security.jwt.JwtProperties;
import com.ject.highfive.global.security.jwt.JwtTokenProvider;
import com.ject.highfive.global.security.jwt.RefreshTokenClaims;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class AuthService {

  private final JwtTokenProvider jwtTokenProvider;
  private final JwtProperties jwtProperties;
  private final RefreshTokenRepository refreshTokenRepository;
  private final ApplicationEventPublisher eventPublisher;
  private final LoginUserChecker loginUserChecker;

  // 로그인 성공 시 새 세션으로 토큰을 발급한다. 기존 리프레시 토큰을 덮어써 다른 기기는 로그아웃된다
  public TokenResponse issueTokens(Long userId) {
    String sessionId = UUID.randomUUID().toString();
    TokenResponse tokens = createTokens(userId, sessionId);
    refreshTokenRepository.save(
        userId, sessionId, tokens.refreshToken(), jwtProperties.refreshTokenExpiry());
    return tokens;
  }

  // 같은 세션 ID로 새 토큰을 발급하고 저장된 토큰을 바꾼다.
  // 탈퇴·미존재 회원은 AUTH_004, 이용 제한 회원은 리프레시 토큰을 삭제하고 AUTH_010(+안내 data).
  // 그사이 다른 기기에서 로그인해 세션이 바뀌었으면 AUTH_008, 그 밖의 실패
  // (잘못됐거나 만료된 토큰·로그아웃·같은 세션의 이미 쓴 토큰·세션 ID 없는 예전 토큰)는 AUTH_004
  public TokenResponse refresh(String refreshToken) {
    RefreshTokenClaims claims = parseRefreshToken(refreshToken);
    if (claims.sessionId() == null || claims.sessionId().isBlank()) {
      throw new BusinessException(AuthErrorCode.REFRESH_TOKEN_INVALID);
    }
    LoginCheckResult loginCheck = loginUserChecker.check(claims.userId());
    if (loginCheck.isUnavailable()) {
      refreshTokenRepository.deleteByUserId(claims.userId());
      throw new BusinessException(AuthErrorCode.REFRESH_TOKEN_INVALID);
    }
    if (loginCheck.isRestricted()) {
      refreshTokenRepository.deleteByUserId(claims.userId());
      throw new UserRestrictedException(loginCheck.restrictionInfo());
    }
    TokenResponse tokens = createTokens(claims.userId(), claims.sessionId());
    RotateResult result =
        refreshTokenRepository.rotate(
            claims.userId(),
            claims.sessionId(),
            refreshToken,
            tokens.refreshToken(),
            jwtProperties.refreshTokenExpiry());
    return switch (result) {
      case ROTATED -> tokens;
      case OTHER_SESSION -> throw new BusinessException(AuthErrorCode.LOGGED_IN_ELSEWHERE);
      case STALE_TOKEN, NOT_FOUND ->
          throw new BusinessException(AuthErrorCode.REFRESH_TOKEN_INVALID);
    };
  }

  // 이용 제한 회원의 로그인 시도 등에서 기존 리프레시 토큰만 즉시 폐기한다
  public void revokeRefreshToken(Long userId) {
    refreshTokenRepository.deleteByUserId(userId);
  }

  // 리프레시 토큰을 지우고, 이 기기로 푸시가 가지 않도록 기기 토큰 삭제를 알린다(알림 쪽 리스너)
  public void logout(Long userId) {
    refreshTokenRepository.deleteByUserId(userId);
    eventPublisher.publishEvent(new UserLoggedOutEvent(userId));
  }

  private TokenResponse createTokens(Long userId, String sessionId) {
    return new TokenResponse(
        jwtTokenProvider.createAccessToken(userId),
        jwtTokenProvider.createRefreshToken(userId, sessionId));
  }

  private RefreshTokenClaims parseRefreshToken(String refreshToken) {
    try {
      return jwtTokenProvider.parseRefresh(refreshToken);
    } catch (BusinessException e) {
      throw new BusinessException(AuthErrorCode.REFRESH_TOKEN_INVALID);
    }
  }
}
