package com.ject.highfive.report.dto;

import com.ject.highfive.report.entity.Report;
import com.ject.highfive.report.entity.ReportReason;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record ReportCreateRequest(
    @Schema(
            description =
                "신고 사유. SPAM_AD 스팸·광고, ABUSE_HARASSMENT 욕설·괴롭힘, OBSCENE_VIOLENT 음란·폭력,"
                    + " IMPERSONATION 사칭, ETC 기타",
            example = "ABUSE_HARASSMENT")
        @NotNull(message = "신고 사유를 선택해 주세요.")
        ReportReason reason,
    @Schema(description = "기타 사유의 내용 (ETC면 필수, 100자 이하). 다른 사유면 보내도 저장하지 않는다")
        @Size(max = Report.REASON_DETAIL_MAX_LENGTH, message = "기타 사유는 100자 이하여야 합니다.")
        String detail) {}
