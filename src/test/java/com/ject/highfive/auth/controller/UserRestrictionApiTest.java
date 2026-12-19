package com.ject.highfive.auth.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.nullValue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.ject.highfive.auth.apple.AppleTokenClient;
import com.ject.highfive.auth.oidc.OidcTokenVerifier;
import com.ject.highfive.auth.oidc.SocialUserInfo;
import com.ject.highfive.auth.repository.RefreshTokenRepository;
import com.ject.highfive.auth.repository.RefreshTokenRepository.RotateResult;
import com.ject.highfive.global.exception.UserRestrictionInfo;
import com.ject.highfive.global.security.jwt.JwtTokenProvider;
import com.ject.highfive.notification.entity.DevicePlatform;
import com.ject.highfive.notification.entity.DeviceToken;
import com.ject.highfive.notification.repository.DeviceTokenRepository;
import com.ject.highfive.user.entity.SocialProvider;
import com.ject.highfive.user.entity.User;
import com.ject.highfive.user.entity.UserRestriction;
import com.ject.highfive.user.entity.UserSocialAccount;
import com.ject.highfive.user.entity.UserStatus;
import com.ject.highfive.user.repository.UserRepository;
import com.ject.highfive.user.repository.UserRestrictionRepository;
import com.ject.highfive.user.repository.UserSocialAccountRepository;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

// 이용 제한 계정의 로그인·재발급·인증 필터·로그아웃·공개 API·자동 만료·수동 해제 흐름을 확인한다
@SpringBootTest
@AutoConfigureMockMvc
class UserRestrictionApiTest {

  private static final LocalDateTime FUTURE_UNTIL = LocalDateTime.of(2099, 12, 10, 23, 59, 59);

  @Autowired MockMvc mockMvc;
  @Autowired JwtTokenProvider jwtTokenProvider;
  @Autowired UserRepository userRepository;
  @Autowired UserSocialAccountRepository userSocialAccountRepository;
  @Autowired UserRestrictionRepository userRestrictionRepository;
  @Autowired DeviceTokenRepository deviceTokenRepository;
  @MockitoBean RefreshTokenRepository refreshTokenRepository;
  @MockitoBean OidcTokenVerifier oidcTokenVerifier;
  @MockitoBean AppleTokenClient appleTokenClient;

  private User createSocialUser(SocialProvider provider, String providerUserId) {
    User user = userRepository.save(User.signUp());
    userSocialAccountRepository.save(
        UserSocialAccount.builder()
            .user(user)
            .provider(provider)
            .providerUserId(providerUserId)
            .build());
    return user;
  }

  private String bearer(Long userId) {
    return "Bearer " + jwtTokenProvider.createAccessToken(userId);
  }

  @Test
  @DisplayName("기간 제한 회원이 소셜 로그인하면 토큰을 발급하지 않고 403 AUTH_010과 사유·종료 시각·문의 이메일을 내려준다")
  void temporaryRestrictedUserBlockedOnLogin() throws Exception {
    String sub = "restricted-apple-" + UUID.randomUUID();
    User user = createSocialUser(SocialProvider.APPLE, sub);
    userRestrictionRepository.save(
        UserRestriction.builder()
            .userId(user.getId())
            .reason("욕설, 괴롭힘")
            .restrictedUntil(FUTURE_UNTIL)
            .build());
    given(oidcTokenVerifier.verify(SocialProvider.APPLE, "apple-restricted-token"))
        .willReturn(new SocialUserInfo(sub, List.of()));

    mockMvc
        .perform(
            post("/api/v1/auth/login/apple")
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    "{\"token\":\"apple-restricted-token\","
                        + "\"authorizationCode\":\"auth-code-skip\"}"))
        .andExpect(status().isForbidden())
        .andExpect(jsonPath("$.status").value(403))
        .andExpect(jsonPath("$.code").value("AUTH_010"))
        .andExpect(jsonPath("$.message").value("이용이 제한된 계정입니다."))
        .andExpect(jsonPath("$.data.reason").value("욕설, 괴롭힘"))
        .andExpect(jsonPath("$.data.restrictedUntil").value("2099-12-10T23:59:59"))
        .andExpect(jsonPath("$.data.contactEmail").value(UserRestrictionInfo.CONTACT_EMAIL));

    verify(refreshTokenRepository).deleteByUserId(user.getId());
    verify(refreshTokenRepository, never()).save(eq(user.getId()), any(), any(), any());
    verify(appleTokenClient, never()).exchangeRefreshToken(any(), any());
  }

  @Test
  @DisplayName("영구 제한·사유 미입력 회원은 기본 사유와 restrictedUntil null이 생략되지 않고 내려간다")
  void permanentRestrictedUserWithBlankReasonUsesDefaultAndNullUntil() throws Exception {
    String sub = "restricted-perm-" + UUID.randomUUID();
    User user = createSocialUser(SocialProvider.KAKAO, sub);
    userRestrictionRepository.save(
        UserRestriction.builder().userId(user.getId()).reason("   ").restrictedUntil(null).build());
    given(oidcTokenVerifier.verify(SocialProvider.KAKAO, "kakao-perm-token"))
        .willReturn(new SocialUserInfo(sub, List.of()));

    mockMvc
        .perform(
            post("/api/v1/auth/login/kakao")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"token\":\"kakao-perm-token\"}"))
        .andExpect(status().isForbidden())
        .andExpect(jsonPath("$.code").value("AUTH_010"))
        .andExpect(jsonPath("$.data.reason").value(UserRestrictionInfo.DEFAULT_REASON))
        .andExpect(jsonPath("$.data.restrictedUntil").value(nullValue()))
        .andExpect(jsonPath("$.data.contactEmail").value(UserRestrictionInfo.CONTACT_EMAIL));

    // 인증 필터 경로(SecurityErrorResponseWriter)에서도 restrictedUntil null이 생략되지 않는다
    mockMvc
        .perform(get("/api/v1/users/me").header(HttpHeaders.AUTHORIZATION, bearer(user.getId())))
        .andExpect(status().isForbidden())
        .andExpect(jsonPath("$.status").value(403))
        .andExpect(jsonPath("$.code").value("AUTH_010"))
        .andExpect(jsonPath("$.data.reason").value(UserRestrictionInfo.DEFAULT_REASON))
        .andExpect(jsonPath("$.data.restrictedUntil").value(nullValue()))
        .andExpect(jsonPath("$.data.contactEmail").value(UserRestrictionInfo.CONTACT_EMAIL));
  }

  @Test
  @DisplayName("제한 회원이 토큰 재발급을 시도하면 리프레시 토큰을 지우고 403 AUTH_010, 탈퇴 회원은 401 AUTH_004")
  void refreshRejectsRestrictedAndWithdrawnUsers() throws Exception {
    User restricted = userRepository.save(User.signUp());
    userRestrictionRepository.save(
        UserRestriction.builder()
            .userId(restricted.getId())
            .reason("반복 신고")
            .restrictedUntil(FUTURE_UNTIL)
            .build());
    String restrictedRefresh = jwtTokenProvider.createRefreshToken(restricted.getId());

    mockMvc
        .perform(
            post("/api/v1/auth/refresh")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"refreshToken\":\"" + restrictedRefresh + "\"}"))
        .andExpect(status().isForbidden())
        .andExpect(jsonPath("$.status").value(403))
        .andExpect(jsonPath("$.code").value("AUTH_010"))
        .andExpect(jsonPath("$.data.reason").value("반복 신고"))
        .andExpect(jsonPath("$.data.restrictedUntil").value("2099-12-10T23:59:59"))
        .andExpect(jsonPath("$.data.contactEmail").value(UserRestrictionInfo.CONTACT_EMAIL));
    verify(refreshTokenRepository).deleteByUserId(restricted.getId());
    verify(refreshTokenRepository, never())
        .rotate(eq(restricted.getId()), any(), any(), any(), any());

    User withdrawn = User.signUp();
    withdrawn.withdraw(LocalDateTime.now());
    Long withdrawnId = userRepository.save(withdrawn).getId();
    String withdrawnRefresh = jwtTokenProvider.createRefreshToken(withdrawnId);

    mockMvc
        .perform(
            post("/api/v1/auth/refresh")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"refreshToken\":\"" + withdrawnRefresh + "\"}"))
        .andExpect(status().isUnauthorized())
        .andExpect(jsonPath("$.code").value("AUTH_004"));
    verify(refreshTokenRepository).deleteByUserId(withdrawnId);
  }

  @Test
  @DisplayName("제한 회원은 일반 API에서 403 AUTH_010이지만 로그아웃과 공개 API는 정상 처리된다")
  void restrictedUserCanLogoutAndCallPublicApis() throws Exception {
    User user = userRepository.save(User.signUp());
    userRestrictionRepository.save(
        UserRestriction.builder()
            .userId(user.getId())
            .reason("욕설, 괴롭힘")
            .restrictedUntil(FUTURE_UNTIL)
            .build());
    deviceTokenRepository.save(
        DeviceToken.builder()
            .userId(user.getId())
            .platform(DevicePlatform.IOS)
            .token("fcm-restricted-" + UUID.randomUUID())
            .lastUsedAt(LocalDateTime.now())
            .build());

    mockMvc
        .perform(
            get("/api/v1/codes?types=GENRE")
                .header(HttpHeaders.AUTHORIZATION, bearer(user.getId())))
        .andExpect(status().isForbidden())
        .andExpect(jsonPath("$.code").value("AUTH_010"))
        .andExpect(jsonPath("$.data.reason").value("욕설, 괴롭힘"))
        .andExpect(jsonPath("$.data.restrictedUntil").value("2099-12-10T23:59:59"))
        .andExpect(jsonPath("$.data.contactEmail").value(UserRestrictionInfo.CONTACT_EMAIL));

    // 공개 API는 기존과 동일하게 통과한다
    mockMvc
        .perform(get("/v3/api-docs").header(HttpHeaders.AUTHORIZATION, bearer(user.getId())))
        .andExpect(status().isOk());

    // 로그아웃은 제한 회원도 허용되어 리프레시 토큰과 기기 토큰을 삭제한다
    mockMvc
        .perform(
            post("/api/v1/auth/logout").header(HttpHeaders.AUTHORIZATION, bearer(user.getId())))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data").isEmpty());

    verify(refreshTokenRepository).deleteByUserId(user.getId());
    assertThat(deviceTokenRepository.findAllByUserIdIn(java.util.List.of(user.getId()))).isEmpty();
  }

  @Test
  @DisplayName("기간이 만료되거나 운영자가 해제한 회원은 별도 배치 없이 즉시 로그인·API·재발급이 복구된다")
  void expiredAndLiftedRestrictionsAllowAccessImmediately() throws Exception {
    String expiredSub = "expired-user-" + UUID.randomUUID();
    User expiredUser = createSocialUser(SocialProvider.KAKAO, expiredSub);
    userRestrictionRepository.save(
        UserRestriction.builder()
            .userId(expiredUser.getId())
            .reason("지난 정지")
            .restrictedUntil(LocalDateTime.of(2020, 1, 1, 0, 0))
            .build());
    given(oidcTokenVerifier.verify(SocialProvider.KAKAO, "expired-user-token"))
        .willReturn(new SocialUserInfo(expiredSub, List.of()));

    mockMvc
        .perform(
            post("/api/v1/auth/login/kakao")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"token\":\"expired-user-token\"}"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.accessToken").isNotEmpty());
    mockMvc
        .perform(
            get("/api/v1/codes?types=GENRE")
                .header(HttpHeaders.AUTHORIZATION, bearer(expiredUser.getId())))
        .andExpect(status().isOk());

    User liftedUser = userRepository.save(User.signUp());
    UserRestriction restriction =
        userRestrictionRepository.save(
            UserRestriction.builder()
                .userId(liftedUser.getId())
                .reason("이의 제기 수용")
                .restrictedUntil(null)
                .build());
    restriction.lift(LocalDateTime.now());
    userRestrictionRepository.save(restriction);

    String refreshToken = jwtTokenProvider.createRefreshToken(liftedUser.getId());
    given(
            refreshTokenRepository.rotate(
                eq(liftedUser.getId()), anyString(), eq(refreshToken), anyString(), any()))
        .willReturn(RotateResult.ROTATED);

    mockMvc
        .perform(
            post("/api/v1/auth/refresh")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"refreshToken\":\"" + refreshToken + "\"}"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.accessToken").isNotEmpty());
  }

  @Test
  @DisplayName("탈퇴(WITHDRAWN)와 활성 이용 제한이 겹친 회원은 보호 API·로그아웃·재발급 모두 401 AUTH_004가 우선한다")
  void withdrawnUserWithActiveRestrictionPrioritizesAuth004() throws Exception {
    User withdrawn = User.signUp();
    withdrawn.withdraw(LocalDateTime.now());
    Long userId = userRepository.save(withdrawn).getId();
    userRestrictionRepository.save(
        UserRestriction.builder()
            .userId(userId)
            .reason("활성 제한")
            .restrictedUntil(FUTURE_UNTIL)
            .build());
    String accessHeader = bearer(userId);
    String refreshToken = jwtTokenProvider.createRefreshToken(userId);

    mockMvc
        .perform(get("/api/v1/users/me").header(HttpHeaders.AUTHORIZATION, accessHeader))
        .andExpect(status().isUnauthorized())
        .andExpect(jsonPath("$.code").value("AUTH_004"));
    mockMvc
        .perform(post("/api/v1/auth/logout").header(HttpHeaders.AUTHORIZATION, accessHeader))
        .andExpect(status().isUnauthorized())
        .andExpect(jsonPath("$.code").value("AUTH_004"));
    mockMvc
        .perform(
            post("/api/v1/auth/refresh")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"refreshToken\":\"" + refreshToken + "\"}"))
        .andExpect(status().isUnauthorized())
        .andExpect(jsonPath("$.code").value("AUTH_004"));
  }

  @Test
  @DisplayName("과거 이용 제한 이력이 남아 있는 회원도 FK 충돌 없이 정상 탈퇴할 수 있다")
  void userWithPastRestrictionWithdrawsWithoutFkConflict() throws Exception {
    User user = userRepository.save(User.signUp());
    UserRestriction pastRestriction =
        userRestrictionRepository.save(
            UserRestriction.builder()
                .userId(user.getId())
                .reason("만료된 과거 정지")
                .restrictedUntil(LocalDateTime.of(2020, 1, 1, 0, 0))
                .build());

    mockMvc
        .perform(delete("/api/v1/users/me").header(HttpHeaders.AUTHORIZATION, bearer(user.getId())))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data").isMap());

    assertThat(userRepository.findById(user.getId()).orElseThrow().getStatus())
        .isEqualTo(UserStatus.WITHDRAWN);
    assertThat(userRestrictionRepository.findById(pastRestriction.getId())).isPresent();
  }
}
