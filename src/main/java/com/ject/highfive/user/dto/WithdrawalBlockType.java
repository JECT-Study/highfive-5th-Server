package com.ject.highfive.user.dto;

// 탈퇴를 막는 이유
public enum WithdrawalBlockType {
  // 다른 팀원이 있는 밴드의 대표자: 먼저 대표자를 위임한다
  LEADER_HAS_MEMBERS,
  // 혼자인 밴드(탈퇴하면 삭제)가 주최·참여 중인 공연이 끝나지 않음. 날짜 미정 공연도 포함
  CONCERT_NOT_ENDED,
  // 혼자인 밴드가 주최한 공연에 취소 처리가 남은 신청(환불 필요·입금 확인 필요)이 있음
  REFUND_PENDING
}
