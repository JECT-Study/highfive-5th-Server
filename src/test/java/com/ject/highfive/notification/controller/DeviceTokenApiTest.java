package com.ject.highfive.notification.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.ject.highfive.auth.repository.RefreshTokenRepository;
import com.ject.highfive.global.security.jwt.JwtTokenProvider;
import com.ject.highfive.notification.entity.DevicePlatform;
import com.ject.highfive.notification.entity.DeviceToken;
import com.ject.highfive.notification.entity.Notification;
import com.ject.highfive.notification.entity.NotificationType;
import com.ject.highfive.notification.repository.DeviceTokenRepository;
import com.ject.highfive.notification.repository.NotificationRepository;
import com.ject.highfive.user.entity.User;
import com.ject.highfive.user.repository.UserRepository;
import java.util.Optional;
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
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

// 푸시 기기 토큰 등록·삭제와 로그아웃·탈퇴 때 정리를 실제 DB(H2)까지 거쳐 확인한다
@SpringBootTest
@AutoConfigureMockMvc
class DeviceTokenApiTest {

  private static final String URL = "/api/v1/device-tokens";

  @Autowired MockMvc mockMvc;
  @Autowired JwtTokenProvider jwtTokenProvider;
  @Autowired UserRepository userRepository;
  @Autowired DeviceTokenRepository deviceTokenRepository;
  @Autowired NotificationRepository notificationRepository;
  @MockitoBean RefreshTokenRepository refreshTokenRepository;

  private Long newUser() {
    return userRepository.save(User.signUp()).getId();
  }

  // 토큰은 UNIQUE이고 테스트끼리 H2 DB를 공유하므로 매번 새로 만든다
  private static String newToken() {
    return "fcm-" + UUID.randomUUID();
  }

  private MockHttpServletRequestBuilder as(Long userId, MockHttpServletRequestBuilder request) {
    return request.header(
        HttpHeaders.AUTHORIZATION, "Bearer " + jwtTokenProvider.createAccessToken(userId));
  }

  private ResultActions register(Long userId, String token, String platform) throws Exception {
    return mockMvc.perform(
        as(userId, put(URL))
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"token\":\"" + token + "\",\"platform\":\"" + platform + "\"}"));
  }

  private Optional<DeviceToken> tokenOf(Long userId) {
    return deviceTokenRepository.findByUserId(userId);
  }

  @Test
  @DisplayName("기기 토큰을 등록한다")
  void registers() throws Exception {
    Long me = newUser();
    String token = newToken();

    register(me, token, "ANDROID").andExpect(status().isOk()).andExpect(jsonPath("$.data").isMap());

    DeviceToken saved = tokenOf(me).orElseThrow();
    assertThat(saved.getToken()).isEqualTo(token);
    assertThat(saved.getPlatform()).isEqualTo(DevicePlatform.ANDROID);
    assertThat(saved.getLastUsedAt()).isNotNull();
  }

  @Test
  @DisplayName("다시 등록하면 계정당 1행을 새 토큰으로 바꾼다")
  void replacesTokenOfSameUser() throws Exception {
    Long me = newUser();
    register(me, newToken(), "ANDROID").andExpect(status().isOk());
    Long rowId = tokenOf(me).orElseThrow().getId();
    String newToken = newToken();

    register(me, newToken, "IOS").andExpect(status().isOk());

    DeviceToken saved = tokenOf(me).orElseThrow();
    assertThat(saved.getId()).isEqualTo(rowId);
    assertThat(saved.getToken()).isEqualTo(newToken);
    assertThat(saved.getPlatform()).isEqualTo(DevicePlatform.IOS);
  }

  @Test
  @DisplayName("같은 기기에서 다른 계정으로 로그인하면 토큰이 새 계정으로 옮겨진다")
  void movesTokenToOtherAccount() throws Exception {
    Long before = newUser();
    Long after = newUser();
    String token = newToken();
    register(before, token, "ANDROID").andExpect(status().isOk());

    register(after, token, "ANDROID").andExpect(status().isOk());

    assertThat(tokenOf(before)).isEmpty();
    assertThat(tokenOf(after).orElseThrow().getToken()).isEqualTo(token);
  }

  @Test
  @DisplayName("기기 토큰을 지운다. 없어도 성공한다")
  void deletes() throws Exception {
    Long me = newUser();
    register(me, newToken(), "IOS").andExpect(status().isOk());

    mockMvc.perform(as(me, delete(URL))).andExpect(status().isOk());
    mockMvc.perform(as(me, delete(URL))).andExpect(status().isOk());

    assertThat(tokenOf(me)).isEmpty();
  }

  @Test
  @DisplayName("토큰이 비었거나 플랫폼이 목록에 없으면 400 COMMON_004")
  void rejectsInvalidRequest() throws Exception {
    Long me = newUser();

    register(me, "", "ANDROID")
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("COMMON_004"))
        .andExpect(jsonPath("$.errors[0].field").value("token"));
    register(me, newToken(), "WEB")
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("COMMON_004"))
        .andExpect(jsonPath("$.errors[0].field").value("platform"));
    register(me, "a".repeat(DeviceToken.TOKEN_MAX_LENGTH + 1), "ANDROID")
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.errors[0].field").value("token"));
    assertThat(tokenOf(me)).isEmpty();
  }

  @Test
  @DisplayName("로그인하지 않으면 401 AUTH_001")
  void requiresLogin() throws Exception {
    mockMvc
        .perform(put(URL).contentType(MediaType.APPLICATION_JSON).content("{}"))
        .andExpect(status().isUnauthorized())
        .andExpect(jsonPath("$.code").value("AUTH_001"));
  }

  @Test
  @DisplayName("로그아웃하면 기기 토큰을 지워 그 기기로 푸시가 가지 않는다")
  void logoutDeletesToken() throws Exception {
    Long me = newUser();
    register(me, newToken(), "ANDROID").andExpect(status().isOk());

    mockMvc.perform(as(me, post("/api/v1/auth/logout"))).andExpect(status().isOk());

    assertThat(tokenOf(me)).isEmpty();
  }

  @Test
  @DisplayName("탈퇴하면 기기 토큰과 받은 알림을 지운다. 다른 회원 것은 남는다")
  void withdrawalDeletesTokenAndNotifications() throws Exception {
    Long me = newUser();
    Long other = newUser();
    register(me, newToken(), "ANDROID").andExpect(status().isOk());
    register(other, newToken(), "IOS").andExpect(status().isOk());
    notificationRepository.save(
        Notification.builder()
            .receiverUserId(me)
            .type(NotificationType.TICKET_CANCELED)
            .title("내 알림")
            .build());
    Notification othersNotification =
        notificationRepository.save(
            Notification.builder()
                .receiverUserId(other)
                .type(NotificationType.TICKET_CANCELED)
                .title("다른 회원 알림")
                .build());

    mockMvc.perform(as(me, delete("/api/v1/users/me"))).andExpect(status().isOk());

    assertThat(tokenOf(me)).isEmpty();
    assertThat(notificationRepository.countByReceiverUserIdAndReadAtIsNull(me)).isZero();
    assertThat(tokenOf(other)).isPresent();
    assertThat(notificationRepository.findById(othersNotification.getId())).isPresent();
  }
}
