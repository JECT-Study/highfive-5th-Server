package com.ject.highfive.user.service;

import com.ject.highfive.user.entity.SocialProvider;
import com.ject.highfive.user.entity.User;
import com.ject.highfive.user.entity.UserSocialAccount;
import com.ject.highfive.user.repository.UserRepository;
import com.ject.highfive.user.repository.UserSocialAccountRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class SocialSignUpService {

  private final UserRepository userRepository;
  private final UserSocialAccountRepository userSocialAccountRepository;

  // 회원(PENDING)과 로그인 수단을 한 트랜잭션으로 만든다.
  // 같은 소셜 계정이 이미 있으면 UNIQUE 위반(DataIntegrityViolationException)으로 전체가 롤백된다
  @Transactional
  public User signUp(SocialProvider provider, String providerUserId) {
    return signUp(provider, providerUserId, null);
  }

  @Transactional
  public User signUp(
      SocialProvider provider, String providerUserId, EncryptedAppleToken appleToken) {
    User user = userRepository.save(User.signUp());
    userSocialAccountRepository.saveAndFlush(
        UserSocialAccount.builder()
            .user(user)
            .provider(provider)
            .providerUserId(providerUserId)
            .appleRefreshToken(appleToken == null ? null : appleToken.refreshToken())
            .appleClientId(appleToken == null ? null : appleToken.clientId())
            .build());
    return user;
  }

  // 기존 애플 회원이 다시 로그인하며 새 인가 코드를 보낸 경우 최신 암호화 refresh token과 번들 ID로 갱신한다
  @Transactional
  public void updateAppleToken(
      SocialProvider provider, String providerUserId, EncryptedAppleToken appleToken) {
    userSocialAccountRepository
        .findByProviderAndProviderUserId(provider, providerUserId)
        .ifPresent(
            account -> account.updateAppleToken(appleToken.refreshToken(), appleToken.clientId()));
  }
}
