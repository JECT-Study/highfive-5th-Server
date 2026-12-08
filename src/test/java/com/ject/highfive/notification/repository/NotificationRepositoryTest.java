package com.ject.highfive.notification.repository;

import static org.assertj.core.api.Assertions.assertThat;

import com.ject.highfive.notification.entity.Notification;
import com.ject.highfive.notification.entity.NotificationType;
import com.ject.highfive.support.MySqlRepositoryTest;
import com.ject.highfive.user.entity.User;
import com.ject.highfive.user.repository.UserRepository;
import java.time.LocalDateTime;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.PageRequest;

// V27 마이그레이션으로 만든 MySQL 테이블에서 목록·안 읽은 수·모두 읽음을 확인한다
@MySqlRepositoryTest
class NotificationRepositoryTest {

  private static final LocalDateTime NOW = LocalDateTime.of(2026, 1, 10, 12, 0);

  @Autowired NotificationRepository notificationRepository;
  @Autowired UserRepository userRepository;

  private Long newUser() {
    return userRepository.saveAndFlush(User.signUp()).getId();
  }

  private Notification notify(Long receiverUserId, NotificationType type) {
    return notificationRepository.saveAndFlush(
        Notification.builder().receiverUserId(receiverUserId).type(type).title("알림").build());
  }

  @Test
  @DisplayName("내 알림을 최신순으로 찾는다")
  void findsMineLatestFirst() {
    Long me = newUser();
    Notification first = notify(me, NotificationType.LEADER_DELEGATED);
    notify(newUser(), NotificationType.LEADER_DELEGATED);
    Notification second = notify(me, NotificationType.REFUND_INQUIRY_FORWARDED);

    assertThat(
            notificationRepository
                .findByReceiverUserIdOrderByCreatedAtDescIdDesc(me, PageRequest.of(0, 10))
                .getContent())
        .extracting(Notification::getId)
        .containsExactly(second.getId(), first.getId());
  }

  @Test
  @DisplayName("모두 읽음은 내 안 읽은 알림만 바꾸고 바꾼 개수를 돌려준다")
  void readsAllUnreadOfReceiver() {
    Long me = newUser();
    Long other = newUser();
    notify(me, NotificationType.LEADER_DELEGATED);
    notify(me, NotificationType.TICKET_CANCELED);
    notify(other, NotificationType.TICKET_CANCELED);

    assertThat(notificationRepository.readAll(me, NOW)).isEqualTo(2);

    assertThat(notificationRepository.countByReceiverUserIdAndReadAtIsNull(me)).isZero();
    assertThat(notificationRepository.countByReceiverUserIdAndReadAtIsNull(other)).isEqualTo(1);
    assertThat(notificationRepository.readAll(me, NOW)).isZero();
  }
}
