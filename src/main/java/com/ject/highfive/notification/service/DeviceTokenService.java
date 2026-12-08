package com.ject.highfive.notification.service;

import com.ject.highfive.global.exception.BusinessException;
import com.ject.highfive.notification.dto.DeviceTokenRequest;
import com.ject.highfive.notification.entity.DevicePlatform;
import com.ject.highfive.notification.entity.DeviceToken;
import com.ject.highfive.notification.repository.DeviceTokenRepository;
import com.ject.highfive.user.entity.UserStatus;
import com.ject.highfive.user.exception.UserErrorCode;
import com.ject.highfive.user.repository.UserRepository;
import java.time.Clock;
import java.time.LocalDateTime;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

// 푸시 기기 토큰 등록·삭제. 회원당 1행, 같은 토큰은 마지막으로 등록한 회원 1명에게만 남는다
@Service
@RequiredArgsConstructor
public class DeviceTokenService {

  private final DeviceTokenRepository deviceTokenRepository;
  private final UserRepository userRepository;
  private final Clock clock;

  // 같은 값으로 다시 불러도 결과가 같다(앱 시작·토큰 갱신마다 불러도 된다).
  // 회원 행을 먼저 잠가 같은 회원의 동시 등록이 둘 다 INSERT해 UNIQUE(user_id)에 걸리지 않게 한다.
  // 잠금 순서(회원 행 먼저)는 탈퇴와 같아서, 등록과 탈퇴가 겹치면 차례로 처리된다
  @Transactional
  public void register(Long userId, DeviceTokenRequest request) {
    // 잠금을 기다리는 사이 탈퇴가 끝났으면 토큰을 남기지 않는다
    userRepository
        .findByIdForUpdate(userId)
        .filter(user -> user.getStatus() != UserStatus.WITHDRAWN)
        .orElseThrow(() -> new BusinessException(UserErrorCode.USER_NOT_FOUND));
    DevicePlatform platform = DevicePlatform.valueOf(request.platform());
    LocalDateTime now = LocalDateTime.now(clock);
    deviceTokenRepository.deleteOthersHavingToken(request.token(), userId);
    deviceTokenRepository
        .findByUserId(userId)
        .ifPresentOrElse(
            deviceToken -> deviceToken.replace(platform, request.token(), now),
            () ->
                deviceTokenRepository.save(
                    DeviceToken.builder()
                        .userId(userId)
                        .platform(platform)
                        .token(request.token())
                        .lastUsedAt(now)
                        .build()));
  }

  // 앱에서 푸시 권한을 끄거나 로그아웃할 때. 없어도 성공
  @Transactional
  public void delete(Long userId) {
    deviceTokenRepository.deleteAllByUserId(userId);
  }

  // FCM이 더 이상 없는 토큰이라고 답했을 때 발송 쪽에서 부른다. 커밋 후 이벤트 처리 중에도
  // 따로 커밋되도록 새 트랜잭션으로 연다
  @Transactional(propagation = Propagation.REQUIRES_NEW)
  public void deleteExpired(Long userId, String token) {
    deviceTokenRepository.deleteByUserIdAndToken(userId, token);
  }
}
