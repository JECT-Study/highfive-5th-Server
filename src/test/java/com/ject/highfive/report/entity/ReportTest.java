package com.ject.highfive.report.entity;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.ject.highfive.global.exception.BusinessException;
import com.ject.highfive.report.exception.ReportErrorCode;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class ReportTest {

  @Test
  @DisplayName("채팅방 신고는 대상 종류가 CHAT_ROOM이고 마지막 메시지를 남긴다")
  void chatRoom() {
    Report report = Report.chatRoom(1L, 10L, 20L, ReportReason.SPAM_AD, null, 99L);

    assertThat(report.getTargetType()).isEqualTo(ReportTargetType.CHAT_ROOM);
    assertThat(report.getTargetId()).isEqualTo(10L);
    assertThat(report.getReportedBandId()).isEqualTo(20L);
    assertThat(report.getChatLastMessageId()).isEqualTo(99L);
  }

  @Test
  @DisplayName("기타는 내용이 필수이고 앞뒤 공백을 지운다")
  void etcNeedsDetail() {
    assertThatThrownBy(() -> Report.chatRoom(1L, 10L, null, ReportReason.ETC, "  ", null))
        .isInstanceOf(BusinessException.class)
        .extracting("errorCode")
        .isEqualTo(ReportErrorCode.DETAIL_REQUIRED);

    Report report = Report.chatRoom(1L, 10L, null, ReportReason.ETC, "  계좌이체 요구  ", null);
    assertThat(report.getReasonDetail()).isEqualTo("계좌이체 요구");
  }

  @Test
  @DisplayName("기타가 아닌 사유에 딸려 온 내용은 저장하지 않는다")
  void otherReasonDropsDetail() {
    Report report = Report.chatRoom(1L, 10L, null, ReportReason.IMPERSONATION, "내용", null);

    assertThat(report.getReasonDetail()).isNull();
  }
}
