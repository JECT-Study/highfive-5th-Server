package com.ject.highfive.user.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.ject.highfive.global.security.jwt.JwtTokenProvider;
import com.ject.highfive.user.entity.User;
import com.ject.highfive.user.repository.UserRepository;
import java.time.LocalDateTime;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

// 계정 설정의 푸시 알림 토글 4개 조회·저장을 실제 DB(H2)까지 거쳐 확인한다
@SpringBootTest
@AutoConfigureMockMvc
class NotificationSettingApiTest {

  private static final String URL = "/api/v1/users/me/notification-settings";

  @Autowired MockMvc mockMvc;
  @Autowired JwtTokenProvider jwtTokenProvider;
  @Autowired UserRepository userRepository;

  private Long newUser() {
    return userRepository.save(User.signUp()).getId();
  }

  private String bearer(Long userId) {
    return "Bearer " + jwtTokenProvider.createAccessToken(userId);
  }

  private ResultActions save(Long userId, String body) throws Exception {
    return mockMvc.perform(
        put(URL)
            .header(HttpHeaders.AUTHORIZATION, bearer(userId))
            .contentType(MediaType.APPLICATION_JSON)
            .content(body));
  }

  @Test
  @DisplayName("가입하면 4개 모두 켜져 있다")
  void allEnabledByDefault() throws Exception {
    Long me = newUser();

    mockMvc
        .perform(get(URL).header(HttpHeaders.AUTHORIZATION, bearer(me)))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.chatEnabled").value(true))
        .andExpect(jsonPath("$.data.inviteEnabled").value(true))
        .andExpect(jsonPath("$.data.concertEnabled").value(true))
        .andExpect(jsonPath("$.data.ticketEnabled").value(true));
  }

  @Test
  @DisplayName("4개를 저장하고 저장된 값을 돌려준다")
  void savesSettings() throws Exception {
    Long me = newUser();

    save(
            me,
            "{\"chatEnabled\":false,\"inviteEnabled\":true,"
                + "\"concertEnabled\":false,\"ticketEnabled\":true}")
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.chatEnabled").value(false))
        .andExpect(jsonPath("$.data.inviteEnabled").value(true))
        .andExpect(jsonPath("$.data.concertEnabled").value(false))
        .andExpect(jsonPath("$.data.ticketEnabled").value(true));

    User saved = userRepository.findById(me).orElseThrow();
    assertThat(saved.isPushChatEnabled()).isFalse();
    assertThat(saved.isPushInviteEnabled()).isTrue();
    assertThat(saved.isPushConcertEnabled()).isFalse();
    assertThat(saved.isPushTicketEnabled()).isTrue();
  }

  @Test
  @DisplayName("4개 중 하나라도 빠지면 400 COMMON_004이고 저장하지 않는다")
  void missingFieldRejected() throws Exception {
    Long me = newUser();

    save(me, "{\"chatEnabled\":false,\"inviteEnabled\":false,\"concertEnabled\":false}")
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("COMMON_004"))
        .andExpect(jsonPath("$.errors[0].field").value("ticketEnabled"));

    assertThat(userRepository.findById(me).orElseThrow().isPushChatEnabled()).isTrue();
  }

  @Test
  @DisplayName("탈퇴한 회원의 토큰이면 401 AUTH_004")
  void withdrawnUserRejected() throws Exception {
    User user = User.signUp();
    user.withdraw(LocalDateTime.now());
    Long withdrawn = userRepository.save(user).getId();

    mockMvc
        .perform(get(URL).header(HttpHeaders.AUTHORIZATION, bearer(withdrawn)))
        .andExpect(status().isUnauthorized())
        .andExpect(jsonPath("$.code").value("AUTH_004"));
  }
}
