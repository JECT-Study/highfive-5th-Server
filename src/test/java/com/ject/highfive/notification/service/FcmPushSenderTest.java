package com.ject.highfive.notification.service;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.google.firebase.messaging.BatchResponse;
import com.google.firebase.messaging.FirebaseMessaging;
import com.google.firebase.messaging.MessagingErrorCode;
import java.util.List;
import java.util.Map;
import java.util.stream.IntStream;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class FcmPushSenderTest {

  private final FirebaseMessaging firebaseMessaging = mock(FirebaseMessaging.class);
  private final DeviceTokenService deviceTokenService = mock(DeviceTokenService.class);
  private final FcmPushSender sender = new FcmPushSender(firebaseMessaging, deviceTokenService);

  private static PushMessage push(long userId) {
    return new PushMessage(userId, "token-" + userId, "제목", null, Map.of("type", "TICKET"));
  }

  @Test
  @DisplayName("만료된 토큰(UNREGISTERED)은 지운다")
  void deletesUnregisteredToken() {
    sender.handleFailure(push(1L), MessagingErrorCode.UNREGISTERED);

    verify(deviceTokenService).deleteExpired(1L, "token-1");
  }

  @Test
  @DisplayName("그 밖의 실패는 토큰을 지우지 않는다")
  void keepsTokenOnOtherErrors() {
    sender.handleFailure(push(1L), MessagingErrorCode.INVALID_ARGUMENT);
    sender.handleFailure(push(1L), MessagingErrorCode.UNAVAILABLE);
    sender.handleFailure(push(1L), null);

    verify(deviceTokenService, never()).deleteExpired(1L, "token-1");
  }

  @Test
  @DisplayName("만료 토큰을 지우다 실패해도 예외를 던지지 않는다")
  void swallowsDeleteFailure() {
    doThrow(new IllegalStateException("db")).when(deviceTokenService).deleteExpired(1L, "token-1");

    assertThatCode(() -> sender.handleFailure(push(1L), MessagingErrorCode.UNREGISTERED))
        .doesNotThrowAnyException();
  }

  @Test
  @DisplayName("500건씩 나눠 보내고, 한 묶음이 실패해도 예외를 던지지 않고 다음 묶음을 보낸다")
  void sendsInBatchesAndSwallowsFailure() throws Exception {
    BatchResponse empty = mock(BatchResponse.class);
    when(empty.getResponses()).thenReturn(List.of());
    when(firebaseMessaging.sendEach(anyList()))
        .thenThrow(new IllegalStateException("network"))
        .thenReturn(empty);
    List<PushMessage> messages =
        IntStream.rangeClosed(1, FcmPushSender.BATCH_SIZE + 1).mapToObj(i -> push(i)).toList();

    assertThatCode(() -> sender.send(messages)).doesNotThrowAnyException();

    verify(firebaseMessaging, times(2)).sendEach(anyList());
  }
}
