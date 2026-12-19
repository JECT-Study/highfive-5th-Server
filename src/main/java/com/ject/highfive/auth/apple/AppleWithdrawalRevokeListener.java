package com.ject.highfive.auth.apple;

import com.ject.highfive.user.service.UserWithdrawnEvent;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

// 탈퇴 트랜잭션이 커밋된 뒤 저장해 둔 애플 refresh token을 복호화해 애플 서버에 폐기(/auth/revoke)를 요청한다.
// DB 커넥션을 점유하지 않고, 탈퇴가 롤백되면 호출하지 않는다. 폐기 실패는 클라이언트 내부에서 경고 로그만 남긴다
@Component
@RequiredArgsConstructor
public class AppleWithdrawalRevokeListener {

  private final AppleTokenEncryptor appleTokenEncryptor;
  private final AppleTokenClient appleTokenClient;

  @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
  public void onUserWithdrawn(UserWithdrawnEvent event) {
    if (event.encryptedAppleRefreshToken() == null
        || event.encryptedAppleRefreshToken().isBlank()) {
      return;
    }
    appleTokenEncryptor
        .decrypt(event.encryptedAppleRefreshToken())
        .ifPresent(token -> appleTokenClient.revokeRefreshToken(token, event.appleClientId()));
  }
}
