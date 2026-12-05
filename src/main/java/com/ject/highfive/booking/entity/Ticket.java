package com.ject.highfive.booking.entity;

import com.ject.highfive.global.common.entity.BaseTimeEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.LocalDateTime;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

// 1매당 QR 1개 (#45). QR에는 신청 id 대신 추측하기 어려운 qrToken을 담는다
@Getter
@Entity
@Table(name = "tickets")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Ticket extends BaseTimeEntity {

  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;

  @Column(name = "booking_id", nullable = false)
  private Long bookingId;

  @Column(name = "qr_token", nullable = false, length = 32)
  private String qrToken;

  @Column(name = "entered_at")
  private LocalDateTime enteredAt;

  @Column(name = "entered_by")
  private Long enteredBy;

  private Ticket(Long bookingId, String qrToken) {
    this.bookingId = bookingId;
    this.qrToken = qrToken;
  }

  public static Ticket issue(Long bookingId) {
    return new Ticket(bookingId, UUID.randomUUID().toString().replace("-", ""));
  }

  public boolean isEntered() {
    return enteredAt != null;
  }

  // 1명 입장 (#45, #46). 누가 언제 들여보냈는지 남긴다
  public void enter(Long userId, LocalDateTime now) {
    this.enteredAt = now;
    this.enteredBy = userId;
  }
}
