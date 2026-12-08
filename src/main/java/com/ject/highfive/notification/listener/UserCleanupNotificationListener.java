package com.ject.highfive.notification.listener;

import com.ject.highfive.auth.service.UserLoggedOutEvent;
import com.ject.highfive.notification.repository.DeviceTokenRepository;
import com.ject.highfive.notification.repository.NotificationRepository;
import com.ject.highfive.notification.service.DeviceTokenService;
import com.ject.highfive.user.service.UserWithdrawnEvent;
import lombok.RequiredArgsConstructor;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

// 로그아웃·탈퇴한 회원의 알림 데이터를 정리한다. 둘 다 커밋 후가 아니라 발행하는 자리에서 바로 받는다
@Component
@RequiredArgsConstructor
public class UserCleanupNotificationListener {

  private final DeviceTokenService deviceTokenService;
  private final DeviceTokenRepository deviceTokenRepository;
  private final NotificationRepository notificationRepository;

  // 로그아웃은 DB 트랜잭션이 없어 @TransactionalEventListener로는 실행되지 않는다.
  // 삭제는 DeviceTokenService의 트랜잭션에서 한다. 실패하면 로그아웃 API도 실패해 앱이 다시 시도한다
  @EventListener
  public void onLoggedOut(UserLoggedOutEvent event) {
    deviceTokenService.delete(event.userId());
  }

  // 탈퇴 트랜잭션 안에서(커밋 전) 지운다. 장르·포지션·소셜 계정 삭제와 함께 성공하거나 함께 롤백된다.
  // 커밋 후에 받으면 삭제가 커밋되지 않거나, 탈퇴는 됐는데 삭제만 실패할 수 있다
  @EventListener
  public void onWithdrawn(UserWithdrawnEvent event) {
    deviceTokenRepository.deleteAllByUserId(event.userId());
    notificationRepository.deleteAllByReceiverUserId(event.userId());
  }
}
