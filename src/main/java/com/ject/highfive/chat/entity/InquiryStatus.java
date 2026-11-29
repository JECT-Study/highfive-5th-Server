package com.ject.highfive.chat.entity;

// 공고에서 온 문의의 수락 여부. 밴드 프로필 문의(2단계)는 수락·거절이 없어 null이다
public enum InquiryStatus {
  PENDING,
  ACCEPTED,
  REJECTED
}
