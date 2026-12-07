package com.ject.highfive.user.dto;

import com.ject.highfive.user.entity.User;

public record NotificationSettingResponse(
    boolean chatEnabled, boolean inviteEnabled, boolean concertEnabled, boolean ticketEnabled) {

  public static NotificationSettingResponse from(User user) {
    return new NotificationSettingResponse(
        user.isPushChatEnabled(),
        user.isPushInviteEnabled(),
        user.isPushConcertEnabled(),
        user.isPushTicketEnabled());
  }
}
