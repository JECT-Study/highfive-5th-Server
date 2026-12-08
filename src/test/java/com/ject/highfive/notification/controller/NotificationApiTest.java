package com.ject.highfive.notification.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.ject.highfive.global.security.jwt.JwtTokenProvider;
import com.ject.highfive.notification.entity.Notification;
import com.ject.highfive.notification.entity.NotificationTargetType;
import com.ject.highfive.notification.entity.NotificationType;
import com.ject.highfive.notification.repository.NotificationRepository;
import com.ject.highfive.user.entity.User;
import com.ject.highfive.user.repository.UserRepository;
import java.time.LocalDateTime;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

// 알림 페이지 API를 실제 DB(H2)까지 거쳐 확인한다. 회원마다 새로 가입시켜 다른 테스트의 알림과 섞이지 않는다
@SpringBootTest
@AutoConfigureMockMvc
class NotificationApiTest {

  private static final String URL = "/api/v1/notifications";

  @Autowired MockMvc mockMvc;
  @Autowired JwtTokenProvider jwtTokenProvider;
  @Autowired UserRepository userRepository;
  @Autowired NotificationRepository notificationRepository;

  private Long newUser() {
    return userRepository.save(User.signUp()).getId();
  }

  private Notification notify(Long receiverUserId, String title) {
    return notificationRepository.save(
        Notification.builder()
            .receiverUserId(receiverUserId)
            .type(NotificationType.LEADER_DELEGATED)
            .title(title)
            .body("새 대표자가 되었어요.")
            .targetType(NotificationTargetType.BAND)
            .targetId(12L)
            .build());
  }

  private MockHttpServletRequestBuilder as(Long userId, MockHttpServletRequestBuilder request) {
    return request.header(
        HttpHeaders.AUTHORIZATION, "Bearer " + jwtTokenProvider.createAccessToken(userId));
  }

  @Test
  @DisplayName("내 알림만 최신순으로 주고, 분류는 알림 종류에서 정해진다")
  void listsMyNotificationsLatestFirst() throws Exception {
    Long me = newUser();
    Long other = newUser();
    notify(me, "첫 알림");
    notify(other, "다른 회원 알림");
    Notification latest = notify(me, "두 번째 알림");

    mockMvc
        .perform(as(me, get(URL)))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.content[*].title", contains("두 번째 알림", "첫 알림")))
        .andExpect(jsonPath("$.data.content[0].id").value(latest.getId()))
        .andExpect(jsonPath("$.data.content[0].category").value("ROLE"))
        .andExpect(jsonPath("$.data.content[0].type").value("LEADER_DELEGATED"))
        .andExpect(jsonPath("$.data.content[0].body").value("새 대표자가 되었어요."))
        .andExpect(jsonPath("$.data.content[0].targetType").value("BAND"))
        .andExpect(jsonPath("$.data.content[0].targetId").value(12))
        .andExpect(jsonPath("$.data.content[0].isRead").value(false))
        .andExpect(jsonPath("$.data.content[0].createdAt").exists())
        .andExpect(jsonPath("$.data.page").value(1))
        .andExpect(jsonPath("$.data.size").value(10))
        .andExpect(jsonPath("$.data.totalElements").value(2))
        .andExpect(jsonPath("$.data.hasNext").value(false));
  }

  @Test
  @DisplayName("본문·이동 대상이 없는 알림은 null로 준다")
  void nullFieldsKept() throws Exception {
    Long me = newUser();
    notificationRepository.save(
        Notification.builder()
            .receiverUserId(me)
            .type(NotificationType.TICKET_CANCELED)
            .title("티켓이 취소되었어요")
            .build());

    mockMvc
        .perform(as(me, get(URL)))
        .andExpect(jsonPath("$.data.content[0].category").value("TICKET"))
        .andExpect(jsonPath("$.data.content[0].body").value(nullValue()))
        .andExpect(jsonPath("$.data.content[0].targetType").value(nullValue()))
        .andExpect(jsonPath("$.data.content[0].targetId").value(nullValue()));
  }

  @Test
  @DisplayName("page·size로 나눠 주고, size는 최대 100이다")
  void paging() throws Exception {
    Long me = newUser();
    notify(me, "1");
    notify(me, "2");
    notify(me, "3");

    mockMvc
        .perform(as(me, get(URL).param("page", "2").param("size", "2")))
        .andExpect(jsonPath("$.data.content[*].title", contains("1")))
        .andExpect(jsonPath("$.data.page").value(2))
        .andExpect(jsonPath("$.data.totalPages").value(2))
        .andExpect(jsonPath("$.data.hasNext").value(false));
    mockMvc
        .perform(as(me, get(URL).param("page", "0").param("size", "1000")))
        .andExpect(jsonPath("$.data.page").value(1))
        .andExpect(jsonPath("$.data.size").value(100));
    mockMvc
        .perform(as(me, get(URL).param("page", "10001")))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("COMMON_004"));
  }

  @Test
  @DisplayName("안 읽은 내 알림 수만 센다")
  void countsUnread() throws Exception {
    Long me = newUser();
    notify(me, "안 읽음 1");
    notify(me, "안 읽음 2");
    Notification read = notify(me, "읽음");
    read.read(LocalDateTime.now());
    notificationRepository.save(read);
    notify(newUser(), "다른 회원 알림");

    mockMvc
        .perform(as(me, get(URL + "/unread-count")))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.unreadCount").value(2));
  }

  @Test
  @DisplayName("알림을 읽으면 isRead가 true가 되고, 다시 읽어도 성공하며 처음 읽은 시각은 그대로다")
  void readsOne() throws Exception {
    Long me = newUser();
    Notification notification = notify(me, "알림");

    mockMvc
        .perform(as(me, patch(URL + "/" + notification.getId() + "/read")))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.code").value("COMMON_000"));
    LocalDateTime firstReadAt =
        notificationRepository.findById(notification.getId()).orElseThrow().getReadAt();
    mockMvc
        .perform(as(me, patch(URL + "/" + notification.getId() + "/read")))
        .andExpect(status().isOk());

    mockMvc.perform(as(me, get(URL))).andExpect(jsonPath("$.data.content[0].isRead").value(true));
    assertThat(firstReadAt).isNotNull();
    assertThat(notificationRepository.findById(notification.getId()).orElseThrow().getReadAt())
        .isEqualTo(firstReadAt);
  }

  @Test
  @DisplayName("다른 회원의 알림이나 없는 알림을 읽으면 404 NOTIFICATION_001이고 읽음이 되지 않는다")
  void cannotReadOthersNotification() throws Exception {
    Long me = newUser();
    Notification others = notify(newUser(), "다른 회원 알림");

    mockMvc
        .perform(as(me, patch(URL + "/" + others.getId() + "/read")))
        .andExpect(status().isNotFound())
        .andExpect(jsonPath("$.code").value("NOTIFICATION_001"));
    mockMvc
        .perform(as(me, patch(URL + "/999999999/read")))
        .andExpect(status().isNotFound())
        .andExpect(jsonPath("$.code").value("NOTIFICATION_001"));

    assertThat(notificationRepository.findById(others.getId()).orElseThrow().isRead()).isFalse();
  }

  @Test
  @DisplayName("모두 읽음은 내 알림만 읽음으로 바꾼다")
  void readsAllMine() throws Exception {
    Long me = newUser();
    Long other = newUser();
    notify(me, "1");
    notify(me, "2");
    Notification others = notify(other, "다른 회원 알림");

    mockMvc.perform(as(me, patch(URL + "/read-all"))).andExpect(status().isOk());

    mockMvc
        .perform(as(me, get(URL + "/unread-count")))
        .andExpect(jsonPath("$.data.unreadCount").value(0));
    assertThat(notificationRepository.findById(others.getId()).orElseThrow().isRead()).isFalse();
  }

  @Test
  @DisplayName("로그인하지 않으면 401")
  void requiresLogin() throws Exception {
    mockMvc.perform(get(URL)).andExpect(status().isUnauthorized());
  }
}
