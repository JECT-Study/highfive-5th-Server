package com.ject.highfive.chat.service;

// 문의 채팅방이 처음 만들어졌을 때 (#57, #59). 이미 있는 방으로 다시 들어가면 내지 않는다
public record InquiryCreatedEvent(
    Long roomId, Long targetBandId, Long inquirerBandId, Long inquirerUserId) {}
