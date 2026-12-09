package com.ject.highfive.auth.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.ject.highfive.auth.entity.ReviewAccount;
import com.ject.highfive.auth.repository.RefreshTokenRepository;
import com.ject.highfive.auth.repository.ReviewAccountRepository;
import com.ject.highfive.user.entity.User;
import com.ject.highfive.user.entity.UserRestriction;
import com.ject.highfive.user.repository.UserRepository;
import com.ject.highfive.user.repository.UserRestrictionRepository;
import java.time.LocalDateTime;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

// 스토어 심사 테스터용 아이디·비밀번호 로그인 흐름을 확인한다
@SpringBootTest
@AutoConfigureMockMvc
class ReviewLoginApiTest {

  private static final String PASSWORD = "review-Pass-1234";

  @Autowired MockMvc mockMvc;
  @Autowired UserRepository userRepository;
  @Autowired UserRestrictionRepository userRestrictionRepository;
  @Autowired ReviewAccountRepository reviewAccountRepository;
  @Autowired PasswordEncoder passwordEncoder;
  @MockitoBean RefreshTokenRepository refreshTokenRepository;

  private User createReviewAccount(String loginId) {
    User user = userRepository.save(User.signUp());
    reviewAccountRepository.save(
        ReviewAccount.builder()
            .loginId(loginId)
            .passwordHash(passwordEncoder.encode(PASSWORD))
            .userId(user.getId())
            .build());
    return user;
  }

  private ResultActions login(String loginId, String password) throws Exception {
    return mockMvc.perform(
        post("/api/v1/auth/login/review")
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"loginId\":\"" + loginId + "\",\"password\":\"" + password + "\"}"));
  }

  private String newLoginId() {
    return "review-" + UUID.randomUUID().toString().substring(0, 8);
  }

  @Test
  @DisplayName("미리 만든 심사용 계정으로 로그인하면 연결된 회원으로 소셜 로그인과 같은 응답을 받는다")
  void reviewAccountLogsIn() throws Exception {
    String loginId = newLoginId();
    User user = createReviewAccount(loginId);

    login(loginId, PASSWORD)
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.code").value("COMMON_000"))
        .andExpect(jsonPath("$.data.accessToken").isNotEmpty())
        .andExpect(jsonPath("$.data.refreshToken").isNotEmpty())
        .andExpect(jsonPath("$.data.user.id").value(user.getId()))
        .andExpect(jsonPath("$.data.nextStep").isNotEmpty());

    verify(refreshTokenRepository).save(eq(user.getId()), any(), any(), any());
  }

  @Test
  @DisplayName("비밀번호가 틀리면 401 AUTH_011이고 토큰을 발급하지 않는다")
  void wrongPasswordFails() throws Exception {
    String loginId = newLoginId();
    User user = createReviewAccount(loginId);

    login(loginId, "wrong-password")
        .andExpect(status().isUnauthorized())
        .andExpect(jsonPath("$.status").value(401))
        .andExpect(jsonPath("$.code").value("AUTH_011"))
        .andExpect(jsonPath("$.message").value("아이디 또는 비밀번호가 올바르지 않습니다."));

    verify(refreshTokenRepository, never()).save(eq(user.getId()), any(), any(), any());
  }

  @Test
  @DisplayName("없는 아이디와 대소문자만 다른 아이디도 같은 AUTH_011로 실패한다")
  void unknownLoginIdFails() throws Exception {
    String loginId = newLoginId();
    createReviewAccount(loginId);

    login("no-such-" + loginId, PASSWORD)
        .andExpect(status().isUnauthorized())
        .andExpect(jsonPath("$.code").value("AUTH_011"));
    login(loginId.toUpperCase(), PASSWORD)
        .andExpect(status().isUnauthorized())
        .andExpect(jsonPath("$.code").value("AUTH_011"));
  }

  @Test
  @DisplayName("연결된 회원이 탈퇴했으면 비밀번호가 맞아도 AUTH_011로 실패한다")
  void withdrawnUserFails() throws Exception {
    String loginId = newLoginId();
    User user = createReviewAccount(loginId);
    user.withdraw(LocalDateTime.now());
    userRepository.save(user);

    login(loginId, PASSWORD)
        .andExpect(status().isUnauthorized())
        .andExpect(jsonPath("$.code").value("AUTH_011"));
  }

  @Test
  @DisplayName("연결된 회원이 이용 제한 중이면 403 AUTH_010과 제한 안내를 내려주고 리프레시 토큰을 지운다")
  void restrictedUserBlocked() throws Exception {
    String loginId = newLoginId();
    User user = createReviewAccount(loginId);
    userRestrictionRepository.save(
        UserRestriction.builder()
            .userId(user.getId())
            .reason("욕설, 괴롭힘")
            .restrictedUntil(LocalDateTime.of(2099, 12, 10, 23, 59, 59))
            .build());

    login(loginId, PASSWORD)
        .andExpect(status().isForbidden())
        .andExpect(jsonPath("$.code").value("AUTH_010"))
        .andExpect(jsonPath("$.data.reason").value("욕설, 괴롭힘"));

    verify(refreshTokenRepository).deleteByUserId(user.getId());
    verify(refreshTokenRepository, never()).save(eq(user.getId()), any(), any(), any());
  }

  @Test
  @DisplayName("아이디·비밀번호가 비어 있으면 400 COMMON_004와 필드별 사유를 내려준다")
  void blankFieldsFail() throws Exception {
    login("", "")
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("COMMON_004"))
        .andExpect(jsonPath("$.errors.length()").value(2));
  }
}
