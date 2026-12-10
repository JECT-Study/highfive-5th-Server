package com.ject.highfive.report.mail;

import static org.assertj.core.api.Assertions.assertThat;

import com.ject.highfive.report.entity.Report;
import com.ject.highfive.report.entity.ReportReason;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class ReportMailFormatTest {

  @Test
  @DisplayName("메일 본문에 기획서의 항목과 최근 메시지가 들어간다")
  void body() {
    Report report = Report.chatRoom(7L, 10L, 20L, ReportReason.ETC, "계좌이체 요구", 99L);

    String body =
        ReportMailFormat.body(report, List.of("[2026-12-10 10:00] 회원 3 / 밴드 20: 입금해 주세요"));

    assertThat(body)
        .contains("대상 종류: CHAT_ROOM")
        .contains("대상 ID: 10")
        .contains("피신고 밴드 ID: 20")
        .contains("사유: 기타")
        .contains("기타 입력 내용: 계좌이체 요구")
        .contains("신고자 ID: 7")
        .contains("최근 메시지 (오래된 순)")
        .contains("입금해 주세요");
    assertThat(ReportMailFormat.subject(report)).isEqualTo("[하이파이브 신고] CHAT_ROOM 10");
  }

  @Test
  @DisplayName("비어 있는 항목은 -로 적고, 덧붙일 내용이 없으면 최근 메시지 칸을 넣지 않는다")
  void emptyFields() {
    Report report = Report.chatRoom(7L, 10L, null, ReportReason.SPAM_AD, null, null);

    String body = ReportMailFormat.body(report, List.of());

    assertThat(body).contains("피신고 밴드 ID: -").contains("기타 입력 내용: -");
    assertThat(body).doesNotContain("최근 메시지");
  }
}
