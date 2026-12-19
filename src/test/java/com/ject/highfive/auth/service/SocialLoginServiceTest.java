package com.ject.highfive.auth.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.willThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

import com.ject.highfive.auth.apple.AppleRefreshToken;
import com.ject.highfive.auth.apple.AppleTokenClient;
import com.ject.highfive.auth.apple.AppleTokenEncryptor;
import com.ject.highfive.auth.dto.LoginResponse;
import com.ject.highfive.auth.dto.TokenResponse;
import com.ject.highfive.auth.oidc.OidcTokenVerifier;
import com.ject.highfive.auth.oidc.SocialUserInfo;
import com.ject.highfive.global.exception.AuthErrorCode;
import com.ject.highfive.global.exception.BusinessException;
import com.ject.highfive.global.exception.UserRestrictedException;
import com.ject.highfive.global.exception.UserRestrictionInfo;
import com.ject.highfive.global.security.LoginCheckResult;
import com.ject.highfive.global.security.LoginUserChecker;
import com.ject.highfive.user.dto.NextStep;
import com.ject.highfive.user.entity.SocialProvider;
import com.ject.highfive.user.entity.User;
import com.ject.highfive.user.entity.UserSocialAccount;
import com.ject.highfive.user.entity.UserStatus;
import com.ject.highfive.user.repository.UserSocialAccountRepository;
import com.ject.highfive.user.service.ActiveBandChecker;
import com.ject.highfive.user.service.EncryptedAppleToken;
import com.ject.highfive.user.service.NextStepResolver;
import com.ject.highfive.user.service.SocialSignUpService;
import com.ject.highfive.user.service.TermAgreementChecker;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.test.util.ReflectionTestUtils;

class SocialLoginServiceTest {

  private static final String ID_TOKEN = "kakao-id-token";
  private static final String APPLE_APP = "com.ject.highfive";
  private static final SocialUserInfo KAKAO_USER = new SocialUserInfo("kakao-1", List.of());

  private final OidcTokenVerifier oidcTokenVerifier = mock(OidcTokenVerifier.class);
  private final UserSocialAccountRepository accountRepository =
      mock(UserSocialAccountRepository.class);
  private final SocialSignUpService signUpService = mock(SocialSignUpService.class);
  private final AuthService authService = mock(AuthService.class);
  private final AppleTokenClient appleTokenClient = mock(AppleTokenClient.class);
  private final AppleTokenEncryptor appleTokenEncryptor = mock(AppleTokenEncryptor.class);
  private final LoginUserChecker loginUserChecker = mock(LoginUserChecker.class);
  private final SocialLoginService socialLoginService =
      new SocialLoginService(
          oidcTokenVerifier,
          accountRepository,
          signUpService,
          authService,
          // 약관 동의 기록이 없는 상태 (mock 기본값 false → 약관 미동의)
          new NextStepResolver(mock(TermAgreementChecker.class), mock(ActiveBandChecker.class)),
          appleTokenClient,
          appleTokenEncryptor,
          loginUserChecker);

  SocialLoginServiceTest() {
    given(loginUserChecker.check(any())).willReturn(LoginCheckResult.allowed());
  }

  private static User userWithId(long id) {
    User user = User.signUp();
    ReflectionTestUtils.setField(user, "id", id);
    return user;
  }

  private static Optional<UserSocialAccount> accountOf(User user) {
    return Optional.of(
        UserSocialAccount.builder()
            .user(user)
            .provider(SocialProvider.KAKAO)
            .providerUserId(KAKAO_USER.providerUserId())
            .build());
  }

  private void givenVerifiedAndTokens(long userId) {
    given(oidcTokenVerifier.verify(SocialProvider.KAKAO, ID_TOKEN)).willReturn(KAKAO_USER);
    given(authService.issueTokens(userId)).willReturn(new TokenResponse("access", "refresh"));
  }

  @Test
  @DisplayName("처음 로그인하면 PENDING 회원으로 가입시키고 약관 화면으로 보낸다")
  void firstLoginSignsUp() {
    givenVerifiedAndTokens(10L);
    given(accountRepository.findByProviderAndProviderUserId(SocialProvider.KAKAO, "kakao-1"))
        .willReturn(Optional.empty());
    given(signUpService.signUp(SocialProvider.KAKAO, "kakao-1", null)).willReturn(userWithId(10L));

    LoginResponse response = socialLoginService.login("kakao", ID_TOKEN);

    assertThat(response.accessToken()).isEqualTo("access");
    assertThat(response.refreshToken()).isEqualTo("refresh");
    assertThat(response.user().id()).isEqualTo(10L);
    assertThat(response.user().status()).isEqualTo(UserStatus.PENDING);
    assertThat(response.user().nickname()).isNull();
    assertThat(response.nextStep()).isEqualTo(NextStep.TERMS);
  }

  @Test
  @DisplayName("이미 가입한 소셜 계정이면 가입하지 않고 그 회원으로 로그인한다")
  void existingAccountLogsIn() {
    givenVerifiedAndTokens(10L);
    given(accountRepository.findByProviderAndProviderUserId(SocialProvider.KAKAO, "kakao-1"))
        .willReturn(accountOf(userWithId(10L)));

    LoginResponse response = socialLoginService.login("kakao", ID_TOKEN);

    assertThat(response.user().id()).isEqualTo(10L);
    verify(signUpService, never()).signUp(any(), any(), any());
  }

  @Test
  @DisplayName("동시에 처음 로그인해 가입이 겹치면 먼저 가입된 회원으로 로그인한다")
  void concurrentSignUpFallsBackToExistingAccount() {
    givenVerifiedAndTokens(10L);
    given(accountRepository.findByProviderAndProviderUserId(SocialProvider.KAKAO, "kakao-1"))
        .willReturn(Optional.empty())
        .willReturn(accountOf(userWithId(10L)));
    willThrow(new DataIntegrityViolationException("duplicate"))
        .given(signUpService)
        .signUp(any(), any(), any());

    LoginResponse response = socialLoginService.login("kakao", ID_TOKEN);

    assertThat(response.user().id()).isEqualTo(10L);
  }

  @Test
  @DisplayName("kakao·google·apple이 아닌 provider는 AUTH_007이고 토큰을 검증하지 않는다")
  void unsupportedProviderIsRejected() {
    for (String provider : new String[] {"naver", "KAKAO", ""}) {
      assertThatThrownBy(() -> socialLoginService.login(provider, ID_TOKEN))
          .isInstanceOf(BusinessException.class)
          .extracting(e -> ((BusinessException) e).getErrorCode())
          .isEqualTo(AuthErrorCode.UNSUPPORTED_PROVIDER);
    }
    verifyNoInteractions(oidcTokenVerifier);
  }

  @Test
  @DisplayName("ID 토큰 검증에 실패하면 가입·토큰 발급을 하지 않는다")
  void invalidIdTokenStopsLogin() {
    given(oidcTokenVerifier.verify(SocialProvider.KAKAO, ID_TOKEN))
        .willThrow(new BusinessException(AuthErrorCode.SOCIAL_TOKEN_INVALID));

    assertThatThrownBy(() -> socialLoginService.login("kakao", ID_TOKEN))
        .isInstanceOf(BusinessException.class);
    verifyNoInteractions(signUpService, authService);
  }

  @Test
  @DisplayName("애플 신규 로그인에 인가 코드가 있으면 refresh token을 교환·암호화해 가입 시 저장한다")
  void appleFirstLoginExchangesAndStoresEncryptedRefreshToken() {
    given(oidcTokenVerifier.verify(SocialProvider.APPLE, "apple-id-token"))
        .willReturn(new SocialUserInfo("apple-sub-1", List.of(APPLE_APP)));
    given(appleTokenClient.exchangeRefreshToken("apple-auth-code", List.of(APPLE_APP)))
        .willReturn(Optional.of(new AppleRefreshToken("plain-apple-rt", APPLE_APP)));
    given(appleTokenEncryptor.encrypt("plain-apple-rt")).willReturn("enc-apple-rt");
    given(accountRepository.findByProviderAndProviderUserId(SocialProvider.APPLE, "apple-sub-1"))
        .willReturn(Optional.empty());
    given(
            signUpService.signUp(
                SocialProvider.APPLE,
                "apple-sub-1",
                new EncryptedAppleToken("enc-apple-rt", APPLE_APP)))
        .willReturn(userWithId(20L));
    given(authService.issueTokens(20L)).willReturn(new TokenResponse("access", "refresh"));

    LoginResponse response = socialLoginService.login("apple", "apple-id-token", "apple-auth-code");

    assertThat(response.user().id()).isEqualTo(20L);
    verify(signUpService)
        .signUp(
            SocialProvider.APPLE,
            "apple-sub-1",
            new EncryptedAppleToken("enc-apple-rt", APPLE_APP));
  }

  @Test
  @DisplayName("기존 애플 회원이 새 인가 코드로 다시 로그인하면 암호화한 refresh token을 갱신한다")
  void appleExistingLoginUpdatesEncryptedRefreshToken() {
    User existing = userWithId(21L);
    given(oidcTokenVerifier.verify(SocialProvider.APPLE, "apple-id-token"))
        .willReturn(new SocialUserInfo("apple-sub-2", List.of(APPLE_APP)));
    given(appleTokenClient.exchangeRefreshToken("apple-auth-code-2", List.of(APPLE_APP)))
        .willReturn(Optional.of(new AppleRefreshToken("plain-apple-rt-2", APPLE_APP)));
    given(appleTokenEncryptor.encrypt("plain-apple-rt-2")).willReturn("enc-apple-rt-2");
    given(accountRepository.findByProviderAndProviderUserId(SocialProvider.APPLE, "apple-sub-2"))
        .willReturn(
            Optional.of(
                UserSocialAccount.builder()
                    .user(existing)
                    .provider(SocialProvider.APPLE)
                    .providerUserId("apple-sub-2")
                    .build()));
    given(authService.issueTokens(21L)).willReturn(new TokenResponse("access", "refresh"));

    LoginResponse response =
        socialLoginService.login("apple", "apple-id-token", "apple-auth-code-2");

    assertThat(response.user().id()).isEqualTo(21L);
    verify(signUpService)
        .updateAppleToken(
            SocialProvider.APPLE,
            "apple-sub-2",
            new EncryptedAppleToken("enc-apple-rt-2", APPLE_APP));
    verify(signUpService, never()).signUp(any(), any(), any());
  }

  @Test
  @DisplayName("애플 토큰 교환이 비어 있거나 카카오 로그인에 인가 코드가 와도 로그인은 정상 완료된다")
  void appleExchangeEmptyOrNonAppleAuthorizationCodeStillLogsIn() {
    givenVerifiedAndTokens(10L);
    given(accountRepository.findByProviderAndProviderUserId(SocialProvider.KAKAO, "kakao-1"))
        .willReturn(accountOf(userWithId(10L)));

    socialLoginService.login("kakao", ID_TOKEN, "ignored-code");
    verifyNoInteractions(appleTokenClient, appleTokenEncryptor);

    given(oidcTokenVerifier.verify(SocialProvider.APPLE, "apple-id-token"))
        .willReturn(new SocialUserInfo("apple-sub-3", List.of(APPLE_APP)));
    given(appleTokenClient.exchangeRefreshToken("failing-code", List.of(APPLE_APP)))
        .willReturn(Optional.empty());
    given(accountRepository.findByProviderAndProviderUserId(SocialProvider.APPLE, "apple-sub-3"))
        .willReturn(Optional.empty());
    given(signUpService.signUp(SocialProvider.APPLE, "apple-sub-3", null))
        .willReturn(userWithId(22L));
    given(authService.issueTokens(22L)).willReturn(new TokenResponse("access", "refresh"));

    LoginResponse response = socialLoginService.login("apple", "apple-id-token", "failing-code");

    assertThat(response.user().id()).isEqualTo(22L);
    verify(signUpService).signUp(SocialProvider.APPLE, "apple-sub-3", null);
  }

  @Test
  @DisplayName("기존 애플 회원의 토큰 교환이 실패하면 저장된 refresh token과 번들 ID를 건드리지 않는다")
  void failedExchangeKeepsStoredAppleToken() {
    UserSocialAccount account =
        UserSocialAccount.builder()
            .user(userWithId(24L))
            .provider(SocialProvider.APPLE)
            .providerUserId("apple-sub-5")
            .appleRefreshToken("enc-old")
            .appleClientId(APPLE_APP)
            .build();
    given(oidcTokenVerifier.verify(SocialProvider.APPLE, "apple-id-token"))
        .willReturn(new SocialUserInfo("apple-sub-5", List.of(APPLE_APP)));
    given(appleTokenClient.exchangeRefreshToken("failing-code", List.of(APPLE_APP)))
        .willReturn(Optional.empty());
    given(accountRepository.findByProviderAndProviderUserId(SocialProvider.APPLE, "apple-sub-5"))
        .willReturn(Optional.of(account));
    given(authService.issueTokens(24L)).willReturn(new TokenResponse("access", "refresh"));

    socialLoginService.login("apple", "apple-id-token", "failing-code");

    verifyNoInteractions(signUpService);
    assertThat(account.getAppleRefreshToken()).isEqualTo("enc-old");
    assertThat(account.getAppleClientId()).isEqualTo(APPLE_APP);
  }

  @Test
  @DisplayName("애플 동시 첫 로그인 폴백 시에도 암호화한 refresh token을 갱신한다")
  void appleConcurrentSignUpFallbackUpdatesEncryptedRefreshToken() {
    User existing = userWithId(23L);
    given(oidcTokenVerifier.verify(SocialProvider.APPLE, "apple-id-token"))
        .willReturn(new SocialUserInfo("apple-sub-4", List.of(APPLE_APP)));
    given(appleTokenClient.exchangeRefreshToken("apple-auth-code-4", List.of(APPLE_APP)))
        .willReturn(Optional.of(new AppleRefreshToken("plain-apple-rt-4", APPLE_APP)));
    given(appleTokenEncryptor.encrypt("plain-apple-rt-4")).willReturn("enc-apple-rt-4");
    given(accountRepository.findByProviderAndProviderUserId(SocialProvider.APPLE, "apple-sub-4"))
        .willReturn(Optional.empty())
        .willReturn(
            Optional.of(
                UserSocialAccount.builder()
                    .user(existing)
                    .provider(SocialProvider.APPLE)
                    .providerUserId("apple-sub-4")
                    .build()));
    willThrow(new DataIntegrityViolationException("duplicate"))
        .given(signUpService)
        .signUp(
            SocialProvider.APPLE,
            "apple-sub-4",
            new EncryptedAppleToken("enc-apple-rt-4", APPLE_APP));
    given(authService.issueTokens(23L)).willReturn(new TokenResponse("access", "refresh"));

    LoginResponse response =
        socialLoginService.login("apple", "apple-id-token", "apple-auth-code-4");

    assertThat(response.user().id()).isEqualTo(23L);
    verify(signUpService)
        .updateAppleToken(
            SocialProvider.APPLE,
            "apple-sub-4",
            new EncryptedAppleToken("enc-apple-rt-4", APPLE_APP));
  }

  @Test
  @DisplayName("이용 제한 회원이 애플 로그인하면 애플 토큰 교환·발급을 건너뛰고 기존 리프레시 토큰을 지운 뒤 AUTH_010")
  void restrictedAppleUserSkipsAppleExchangeAndTokenIssuance() {
    User restricted = userWithId(30L);
    UserRestrictionInfo info = UserRestrictionInfo.of("욕설, 괴롭힘", null);
    given(oidcTokenVerifier.verify(SocialProvider.APPLE, "apple-id-token"))
        .willReturn(new SocialUserInfo("apple-sub-restricted", List.of(APPLE_APP)));
    given(
            accountRepository.findByProviderAndProviderUserId(
                SocialProvider.APPLE, "apple-sub-restricted"))
        .willReturn(
            Optional.of(
                UserSocialAccount.builder()
                    .user(restricted)
                    .provider(SocialProvider.APPLE)
                    .providerUserId("apple-sub-restricted")
                    .build()));
    given(loginUserChecker.check(30L)).willReturn(LoginCheckResult.restricted(info));

    assertThatThrownBy(() -> socialLoginService.login("apple", "apple-id-token", "apple-auth-code"))
        .isInstanceOf(UserRestrictedException.class)
        .satisfies(
            e -> assertThat(((UserRestrictedException) e).getRestrictionInfo()).isEqualTo(info));

    verify(authService).revokeRefreshToken(30L);
    verify(authService, never()).issueTokens(any());
    verifyNoInteractions(appleTokenClient, appleTokenEncryptor, signUpService);
  }
}
