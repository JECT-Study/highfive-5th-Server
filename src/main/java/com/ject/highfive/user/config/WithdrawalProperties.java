package com.ject.highfive.user.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

// 유저 테스트 기간에만 쓰는 임시 설정 (JECT-339). 환경변수 WITHDRAWAL_RESTRICTION_DISABLED
// true면 탈퇴를 막는 세 조건을 모두 건너뛴다: 다른 팀원이 있는 밴드는 가장 먼저 합류한 팀원에게 대표자를 넘기고,
// 혼자인 밴드는 공연·취소 처리가 남아 있어도 삭제한다. 기본값 false(지금의 탈퇴 제한). 출시 전에는 반드시 끈다
@ConfigurationProperties("withdrawal")
public record WithdrawalProperties(Boolean restrictionDisabled) {

  // 서버 .env에 값 없이 WITHDRAWAL_RESTRICTION_DISABLED= 만 있어도 기본값(제한 유지)이 되게 한다
  public WithdrawalProperties {
    restrictionDisabled = Boolean.TRUE.equals(restrictionDisabled);
  }
}
