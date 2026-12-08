package com.ject.highfive.upload.listener;

import com.ject.highfive.upload.service.UserProfileImageCleaner;
import com.ject.highfive.user.service.UserWithdrawnEvent;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

// 탈퇴 DB 트랜잭션이 커밋된 뒤에 S3 프로필 사진 파일을 지운다.
// DB 롤백 시에는 실행되지 않고, DB 커넥션을 점유한 채 S3를 호출하지 않는다
@Component
@RequiredArgsConstructor
public class UserCleanupUploadListener {

  private final UserProfileImageCleaner userProfileImageCleaner;

  @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
  public void onWithdrawn(UserWithdrawnEvent event) {
    userProfileImageCleaner.deleteAllOf(event.userId());
  }
}
