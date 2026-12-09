package com.ject.highfive.auth.service;

import com.ject.highfive.auth.dto.LoginResponse;
import com.ject.highfive.auth.dto.TokenResponse;
import com.ject.highfive.auth.entity.ReviewAccount;
import com.ject.highfive.auth.repository.ReviewAccountRepository;
import com.ject.highfive.global.exception.AuthErrorCode;
import com.ject.highfive.global.exception.BusinessException;
import com.ject.highfive.global.exception.UserRestrictedException;
import com.ject.highfive.global.security.LoginCheckResult;
import com.ject.highfive.global.security.LoginUserChecker;
import com.ject.highfive.user.entity.User;
import com.ject.highfive.user.repository.UserRepository;
import com.ject.highfive.user.service.NextStepResolver;
import java.util.Optional;
import java.util.UUID;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

// 스토어 심사 테스터용 아이디·비밀번호 로그인. 운영자가 미리 만든 review_accounts 행만 로그인할 수 있고,
// 응답·토큰·이용 제한 처리는 소셜 로그인과 같다
@Service
public class ReviewLoginService {

  private final ReviewAccountRepository reviewAccountRepository;
  private final UserRepository userRepository;
  private final PasswordEncoder passwordEncoder;
  private final LoginUserChecker loginUserChecker;
  private final AuthService authService;
  private final NextStepResolver nextStepResolver;
  // 없는 아이디도 해시 비교를 한 번 해서 응답 시간으로 아이디 존재 여부가 드러나지 않게 한다
  private final String dummyPasswordHash;

  public ReviewLoginService(
      ReviewAccountRepository reviewAccountRepository,
      UserRepository userRepository,
      PasswordEncoder passwordEncoder,
      LoginUserChecker loginUserChecker,
      AuthService authService,
      NextStepResolver nextStepResolver) {
    this.reviewAccountRepository = reviewAccountRepository;
    this.userRepository = userRepository;
    this.passwordEncoder = passwordEncoder;
    this.loginUserChecker = loginUserChecker;
    this.authService = authService;
    this.nextStepResolver = nextStepResolver;
    this.dummyPasswordHash = passwordEncoder.encode(UUID.randomUUID().toString());
  }

  // 아이디·비밀번호가 틀리거나 연결된 회원이 탈퇴·없으면 AUTH_011, 이용 제한 회원은 AUTH_010
  public LoginResponse login(String loginId, String password) {
    Optional<ReviewAccount> account = reviewAccountRepository.findByLoginId(loginId);
    String passwordHash = account.map(ReviewAccount::getPasswordHash).orElse(dummyPasswordHash);
    boolean matches = passwordEncoder.matches(password, passwordHash);
    if (account.isEmpty() || !matches) {
      throw new BusinessException(AuthErrorCode.REVIEW_LOGIN_FAILED);
    }
    Long userId = account.get().getUserId();
    LoginCheckResult loginCheck = loginUserChecker.check(userId);
    if (loginCheck.isRestricted()) {
      authService.revokeRefreshToken(userId);
      throw new UserRestrictedException(loginCheck.restrictionInfo());
    }
    if (!loginCheck.isAllowed()) {
      throw new BusinessException(AuthErrorCode.REVIEW_LOGIN_FAILED);
    }
    User user =
        userRepository
            .findById(userId)
            .orElseThrow(() -> new BusinessException(AuthErrorCode.REVIEW_LOGIN_FAILED));
    TokenResponse tokens = authService.issueTokens(userId);
    return new LoginResponse(
        tokens.accessToken(),
        tokens.refreshToken(),
        LoginResponse.LoginUser.from(user),
        nextStepResolver.resolve(user));
  }
}
