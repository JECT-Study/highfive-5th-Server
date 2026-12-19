package com.ject.highfive.auth.service;

import com.ject.highfive.auth.apple.AppleTokenClient;
import com.ject.highfive.auth.apple.AppleTokenEncryptor;
import com.ject.highfive.auth.dto.LoginResponse;
import com.ject.highfive.auth.dto.TokenResponse;
import com.ject.highfive.auth.oidc.OidcTokenVerifier;
import com.ject.highfive.auth.oidc.SocialUserInfo;
import com.ject.highfive.global.exception.UserRestrictedException;
import com.ject.highfive.global.security.LoginCheckResult;
import com.ject.highfive.global.security.LoginUserChecker;
import com.ject.highfive.user.entity.SocialProvider;
import com.ject.highfive.user.entity.User;
import com.ject.highfive.user.entity.UserSocialAccount;
import com.ject.highfive.user.repository.UserSocialAccountRepository;
import com.ject.highfive.user.service.EncryptedAppleToken;
import com.ject.highfive.user.service.NextStepResolver;
import com.ject.highfive.user.service.SocialSignUpService;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;

// 소셜 로그인: ID 토큰 검증 → 기존 회원 조회·이용 제한 확인 → (애플 인가 코드 교환) → 가입·토큰 갱신 →
// 서비스 토큰 발급 → 다음 화면 안내. 신규 가입과 기존 회원 로그인을 같은 흐름으로 처리한다
@Service
@RequiredArgsConstructor
public class SocialLoginService {

  private final OidcTokenVerifier oidcTokenVerifier;
  private final UserSocialAccountRepository userSocialAccountRepository;
  private final SocialSignUpService socialSignUpService;
  private final AuthService authService;
  private final NextStepResolver nextStepResolver;
  private final AppleTokenClient appleTokenClient;
  private final AppleTokenEncryptor appleTokenEncryptor;
  private final LoginUserChecker loginUserChecker;

  // 지원하지 않는 provider는 AUTH_007, ID 토큰 검증 실패는 AUTH_006, 이용 제한 계정은 AUTH_010
  public LoginResponse login(String providerPath, String idToken) {
    return login(providerPath, idToken, null);
  }

  public LoginResponse login(String providerPath, String idToken, String authorizationCode) {
    SocialProvider provider = SocialProvider.fromPath(providerPath);
    SocialUserInfo socialUser = oidcTokenVerifier.verify(provider, idToken);
    Optional<User> existing = findUser(provider, socialUser);
    if (existing.isPresent()) {
      LoginCheckResult loginCheck = loginUserChecker.check(existing.get().getId());
      if (loginCheck.isRestricted()) {
        // 이용 제한 회원은 애플 /auth/token 교환과 새 토큰 발급을 건너뛰고 기존 리프레시 토큰도 지운다
        authService.revokeRefreshToken(existing.get().getId());
        throw new UserRestrictedException(loginCheck.restrictionInfo());
      }
    }
    // 외부 HTTP 호출(애플 /auth/token)은 DB 트랜잭션 밖에서 수행한다
    EncryptedAppleToken appleToken =
        exchangeAndEncryptAppleToken(provider, socialUser, authorizationCode);
    User user = resolveUser(existing, provider, socialUser, appleToken);
    TokenResponse tokens = authService.issueTokens(user.getId());
    return new LoginResponse(
        tokens.accessToken(),
        tokens.refreshToken(),
        LoginResponse.LoginUser.from(user),
        nextStepResolver.resolve(user));
  }

  private EncryptedAppleToken exchangeAndEncryptAppleToken(
      SocialProvider provider, SocialUserInfo socialUser, String authorizationCode) {
    if (provider != SocialProvider.APPLE
        || authorizationCode == null
        || authorizationCode.isBlank()) {
      return null;
    }
    return appleTokenClient
        .exchangeRefreshToken(authorizationCode, socialUser.audiences())
        .map(
            token ->
                new EncryptedAppleToken(
                    appleTokenEncryptor.encrypt(token.value()), token.clientId()))
        .orElse(null);
  }

  private User resolveUser(
      Optional<User> existing,
      SocialProvider provider,
      SocialUserInfo socialUser,
      EncryptedAppleToken appleToken) {
    if (existing.isPresent()) {
      if (appleToken != null) {
        socialSignUpService.updateAppleToken(provider, socialUser.providerUserId(), appleToken);
      }
      return existing.get();
    }
    return signUp(provider, socialUser, appleToken);
  }

  private Optional<User> findUser(SocialProvider provider, SocialUserInfo socialUser) {
    return userSocialAccountRepository
        .findByProviderAndProviderUserId(provider, socialUser.providerUserId())
        .map(UserSocialAccount::getUser);
  }

  private User signUp(
      SocialProvider provider, SocialUserInfo socialUser, EncryptedAppleToken appleToken) {
    try {
      return socialSignUpService.signUp(provider, socialUser.providerUserId(), appleToken);
    } catch (DataIntegrityViolationException e) {
      // 같은 소셜 계정으로 동시에 처음 로그인하면 한 요청만 가입되고, 나머지는 그 계정으로 로그인한다
      User user = findUser(provider, socialUser).orElseThrow(() -> e);
      if (appleToken != null) {
        socialSignUpService.updateAppleToken(provider, socialUser.providerUserId(), appleToken);
      }
      return user;
    }
  }
}
