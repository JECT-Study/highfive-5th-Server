package com.ject.highfive.auth.service;

// 회원이 로그아웃했다는 이벤트. 로그아웃은 Redis만 쓰고 DB 트랜잭션이 없으므로
// 받는 쪽은 @TransactionalEventListener가 아니라 @EventListener로 받는다(트랜잭션이 없으면 실행되지 않음).
// 구독자: 푸시 기기 토큰 삭제(알림)
public record UserLoggedOutEvent(Long userId) {}
