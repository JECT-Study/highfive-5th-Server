package com.ject.highfive.user.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;

// 4개를 모두 보낸다. "푸시 알림 받기"를 끄면 앱이 4개를 모두 false로 보낸다
public record NotificationSettingRequest(
    @Schema(description = "채팅 메시지·문의") @NotNull(message = "채팅 알림 설정을 입력해 주세요.") Boolean chatEnabled,
    @Schema(description = "초대와 합류·대표자 위임·계좌 주인 지정") @NotNull(message = "초대와 합류 알림 설정을 입력해 주세요.")
        Boolean inviteEnabled,
    @Schema(description = "공연 소식(공연 정보 수정·공지·일정)") @NotNull(message = "공연 소식 알림 설정을 입력해 주세요.")
        Boolean concertEnabled,
    @Schema(description = "티켓 취소·환불") @NotNull(message = "티켓 알림 설정을 입력해 주세요.")
        Boolean ticketEnabled) {}
