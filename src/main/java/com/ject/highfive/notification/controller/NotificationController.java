package com.ject.highfive.notification.controller;

import com.ject.highfive.global.common.response.ApiResponse;
import com.ject.highfive.global.common.response.PageResponse;
import com.ject.highfive.notification.dto.NotificationResponse;
import com.ject.highfive.notification.dto.UnreadCountResponse;
import com.ject.highfive.notification.service.NotificationService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.constraints.Max;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "알림", description = "알림 페이지: 내 알림 목록·안 읽은 수·읽음 처리")
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/notifications")
public class NotificationController {

  private static final int DEFAULT_PAGE_SIZE = 10;
  private static final int MAX_PAGE_SIZE = 100;

  private final NotificationService notificationService;

  @Operation(
      summary = "내 알림 목록",
      description =
          "내가 받은 알림을 최신순으로 페이지 단위로 돌려준다. 분류 필터 없이 전체를 준다.\n\n"
              + "- 푸시 알림 설정을 꺼도 알림은 여기에 쌓인다(설정은 푸시만 막음)\n"
              + "- 새 채팅 메시지는 여기에 쌓이지 않는다(메시지함 안 읽은 표시로 대신)\n"
              + "- category: ROLE(대표자 위임·계좌 주인 지정), CONCERT_NEWS(공연 소식), "
              + "INQUIRY(문의), TICKET(티켓 취소·환불)\n"
              + "- targetType·targetId: 누르면 이동할 대상(BAND·CHAT_ROOM·CONCERT·TICKET_APPLICATION), "
              + "없으면 둘 다 null\n"
              + "- page는 1부터(1보다 작으면 1)·최대 10000, size 기본 10·최대 100(넘으면 100)\n\n"
              + "에러: COMMON_004(10000 넘는 page, 숫자가 아닌 page·size)")
  @GetMapping
  public ApiResponse<PageResponse<NotificationResponse>> getMyNotifications(
      // offset((page-1)*size)이 int를 넘으면 Spring Data가 예외를 던져 500이 나므로 상한을 둔다
      @Parameter(description = "페이지(1부터, 최대 10000)")
          @RequestParam(defaultValue = "1")
          @Max(value = 10000, message = "페이지는 10000 이하여야 합니다.")
          int page,
      @Parameter(description = "페이지 크기(최대 100)") @RequestParam(defaultValue = "10") int size,
      @AuthenticationPrincipal Long userId) {
    return ApiResponse.success(
        notificationService.getMyNotifications(userId, Math.max(page, 1), pageSize(size)));
  }

  @Operation(summary = "안 읽은 알림 수", description = "홈·하단 탭 알림 뱃지에 쓴다.")
  @GetMapping("/unread-count")
  public ApiResponse<UnreadCountResponse> countUnreadNotifications(
      @AuthenticationPrincipal Long userId) {
    return ApiResponse.success(notificationService.countUnread(userId));
  }

  @Operation(
      summary = "알림 읽음",
      description =
          "알림 하나를 읽음으로 바꾼다. 이미 읽은 알림이어도 성공한다.\n\n" + "에러: NOTIFICATION_001(없는 알림이거나 다른 회원의 알림)")
  @PatchMapping("/{notificationId}/read")
  public ApiResponse<Map<String, Object>> readNotification(
      @AuthenticationPrincipal Long userId, @PathVariable Long notificationId) {
    notificationService.read(userId, notificationId);
    return ApiResponse.success();
  }

  @Operation(summary = "알림 모두 읽음", description = "안 읽은 내 알림을 모두 읽음으로 바꾼다. 없어도 성공한다.")
  @PatchMapping("/read-all")
  public ApiResponse<Map<String, Object>> readAllNotifications(
      @AuthenticationPrincipal Long userId) {
    notificationService.readAll(userId);
    return ApiResponse.success();
  }

  private static int pageSize(int size) {
    if (size < 1) {
      return DEFAULT_PAGE_SIZE;
    }
    return Math.min(size, MAX_PAGE_SIZE);
  }
}
