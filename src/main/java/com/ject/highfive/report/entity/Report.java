package com.ject.highfive.report.entity;

import com.ject.highfive.global.exception.BusinessException;
import com.ject.highfive.report.exception.ReportErrorCode;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EntityListeners;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.LocalDateTime;
import java.util.Objects;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.jpa.domain.support.AuditingEntityListener;

// 신고 하나 (#60). 운영자가 DB와 운영 메일로 확인하고 숨김·삭제·이용 제한을 직접 처리한다.
// 신고는 고치지 않아 생성 시각만 둔다. 신고한 사람은 신고 대상에게 알리지 않는다
@Getter
@Entity
@Table(name = "reports")
@EntityListeners(AuditingEntityListener.class)
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Report {

  public static final int REASON_DETAIL_MAX_LENGTH = 100;

  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;

  @Column(name = "reporter_user_id", nullable = false)
  private Long reporterUserId;

  @Enumerated(EnumType.STRING)
  @Column(name = "target_type", nullable = false, length = 30)
  private ReportTargetType targetType;

  @Column(name = "target_id", nullable = false)
  private Long targetId;

  @Column(name = "reported_band_id")
  private Long reportedBandId;

  @Enumerated(EnumType.STRING)
  @Column(name = "reason", nullable = false, length = 30)
  private ReportReason reason;

  @Column(name = "reason_detail", length = REASON_DETAIL_MAX_LENGTH)
  private String reasonDetail;

  @Column(name = "chat_last_message_id")
  private Long chatLastMessageId;

  @CreatedDate
  @Column(name = "created_at", nullable = false, updatable = false)
  private LocalDateTime createdAt;

  private Report(
      Long reporterUserId,
      ReportTargetType targetType,
      Long targetId,
      Long reportedBandId,
      ReportReason reason,
      String reasonDetail,
      Long chatLastMessageId) {
    this.reporterUserId = reporterUserId;
    this.targetType = targetType;
    this.targetId = targetId;
    this.reportedBandId = reportedBandId;
    this.reason = reason;
    this.reasonDetail = reasonDetail;
    this.chatLastMessageId = chatLastMessageId;
  }

  // 채팅방 신고. 채팅방 단위로 받고 횟수 제한이 없다.
  // lastMessageId는 신고 시점의 마지막 메시지 (메시지가 없으면 null)
  public static Report chatRoom(
      Long reporterUserId,
      Long roomId,
      Long reportedBandId,
      ReportReason reason,
      String reasonDetail,
      Long lastMessageId) {
    Objects.requireNonNull(reporterUserId, "reporterUserId");
    Objects.requireNonNull(roomId, "roomId");
    Objects.requireNonNull(reason, "reason");
    return new Report(
        reporterUserId,
        ReportTargetType.CHAT_ROOM,
        roomId,
        reportedBandId,
        reason,
        detailOf(reason, reasonDetail),
        lastMessageId);
  }

  // 기타만 내용을 남기고, 기타는 내용이 있어야 한다. 다른 사유에 딸려 온 내용은 버린다
  private static String detailOf(ReportReason reason, String detail) {
    if (reason != ReportReason.ETC) {
      return null;
    }
    if (detail == null || detail.isBlank()) {
      throw new BusinessException(ReportErrorCode.DETAIL_REQUIRED);
    }
    String stripped = detail.strip();
    if (stripped.length() > REASON_DETAIL_MAX_LENGTH) {
      throw new IllegalArgumentException("기타 사유는 " + REASON_DETAIL_MAX_LENGTH + "자 이하여야 합니다.");
    }
    return stripped;
  }
}
