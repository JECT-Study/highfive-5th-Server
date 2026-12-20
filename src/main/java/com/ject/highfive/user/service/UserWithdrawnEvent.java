package com.ject.highfive.user.service;

import java.time.LocalDateTime;
import java.util.List;

// 회원이 탈퇴했다는 이벤트. 탈퇴 트랜잭션 안에서 발행한다.
// - 개인정보 DB 삭제는 @EventListener(커밋 전, 같은 트랜잭션)로 받아 탈퇴와 함께 성공하거나 함께 롤백되게 한다
//   (구독자: 기기 토큰·받은 알림 삭제 UserCleanupNotificationListener, 찜 삭제 UserCleanupRecruitListener)
// - DB 밖 부수효과는 커밋된 뒤(@TransactionalEventListener AFTER_COMMIT) 처리한다
//   (구독자: S3 프로필 사진 삭제 UserCleanupUploadListener, 애플 토큰 폐기 AppleWithdrawalRevokeListener,
//    열린 채팅 구독 끊기 ChatSubscriptionRevoker)
// 공연·채팅 권한은 소속(ACTIVE)으로 판단하므로 이벤트 없이도 빠진다
public record UserWithdrawnEvent(
    Long userId,
    List<Long> leftBandIds,
    List<Long> deletedBandIds,
    LocalDateTime withdrawnAt,
    String encryptedAppleRefreshToken,
    String appleClientId) {

  // 향후 리스너 로깅 시 암호화 토큰이 그대로 출력되지 않도록 마스킹한다
  @Override
  public String toString() {
    return "UserWithdrawnEvent[userId="
        + userId
        + ", leftBandIds="
        + leftBandIds
        + ", deletedBandIds="
        + deletedBandIds
        + ", withdrawnAt="
        + withdrawnAt
        + ", encryptedAppleRefreshToken="
        + (encryptedAppleRefreshToken == null ? "null" : "[PROTECTED]")
        + ", appleClientId="
        + appleClientId
        + "]";
  }
}
