package com.ject.highfive.chat.service;

import com.ject.highfive.chat.dto.ChatMessageResponse;

// 메시지를 저장했다는 이벤트. 커밋된 뒤 구독자에게 보낸다 (ChatMessageBroadcaster)
public record ChatMessageCreatedEvent(ChatMessageResponse message) {}
