package com.ject.highfive.booking.entity;

import com.ject.highfive.global.common.entity.BaseTimeEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Duration;
import java.time.LocalDateTime;
import lombok.AccessLevel;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Getter
@Entity
@Table(name = "bookings")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Booking extends BaseTimeEntity {

  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;

  @Column(name = "ticket_page_id", nullable = false)
  private Long ticketPageId;

  @Column(name = "name", nullable = false, length = 20)
  private String name;

  // 숫자만 (01012345678)
  @Column(name = "phone", nullable = false, length = 11)
  private String phone;

  @Column(name = "password_hash", nullable = false, length = 60)
  private String passwordHash;

  @Column(name = "depositor_name", nullable = false, length = 20)
  private String depositorName;

  @Column(name = "quantity", nullable = false)
  private int quantity;

  // 신청 당시 가격 x 수량. 무료 공연은 0
  @Column(name = "amount", nullable = false)
  private int amount;

  // null이면 초대 밴드 "선택 안함"
  @Column(name = "invited_band_id")
  private Long invitedBandId;

  @Enumerated(EnumType.STRING)
  @Column(name = "pay_type", nullable = false, length = 10)
  private BookingPayType payType;

  @Enumerated(EnumType.STRING)
  @Column(name = "status", nullable = false, length = 20)
  private BookingStatus status;

  @Enumerated(EnumType.STRING)
  @Column(name = "cancel_state", length = 30)
  private BookingCancelState cancelState;

  @Column(name = "privacy_agreed_at", nullable = false)
  private LocalDateTime privacyAgreedAt;

  @Column(name = "paid_at")
  private LocalDateTime paidAt;

  @Column(name = "paid_by")
  private Long paidBy;

  @Column(name = "canceled_at")
  private LocalDateTime canceledAt;

  @Column(name = "cancel_done_at")
  private LocalDateTime cancelDoneAt;

  @Column(name = "cancel_done_by")
  private Long cancelDoneBy;

  private static final int MAX_LOOKUP_FAILURES = 5;
  private static final Duration LOOKUP_LOCK_DURATION = Duration.ofMinutes(30);

  // 내 티켓 조회·취소에서 비밀번호를 틀린 횟수. 맞히거나 비밀번호를 재설정하면 0
  @Column(name = "lookup_failed_count", nullable = false)
  private int lookupFailedCount;

  @Column(name = "lookup_locked_until")
  private LocalDateTime lookupLockedUntil;

  // 처음 상태: 무료 공연은 바로 입금 완료(#37), 현장 결제는 현장(#48), 그 밖에는 입금 대기
  @Builder
  private Booking(
      Long ticketPageId,
      String name,
      String phone,
      String passwordHash,
      String depositorName,
      int quantity,
      Integer price,
      Long invitedBandId,
      BookingPayType payType,
      LocalDateTime appliedAt) {
    this.ticketPageId = ticketPageId;
    this.name = name;
    this.phone = phone;
    this.passwordHash = passwordHash;
    this.depositorName = depositorName;
    this.quantity = quantity;
    this.invitedBandId = invitedBandId;
    this.privacyAgreedAt = appliedAt;

    boolean free = price == null;
    this.amount = free ? 0 : price * quantity;
    this.payType = free ? BookingPayType.ONLINE : payType;
    if (free) {
      this.status = BookingStatus.PAID;
      this.paidAt = appliedAt;
    } else if (payType == BookingPayType.ONSITE) {
      this.status = BookingStatus.ONSITE;
    } else {
      this.status = BookingStatus.PAYMENT_PENDING;
    }
  }

  // 취소되지 않은 신청. 같은 번호의 중복 신청 판단과 판매 수량 계산에 쓴다
  public boolean isActive() {
    return status != BookingStatus.CANCELED;
  }

  // QR을 가진 상태 (#38, #45)
  public boolean hasTickets() {
    return status == BookingStatus.PAID
        || status == BookingStatus.ONSITE
        || status == BookingStatus.ENTERED;
  }

  // 입금 확인된 유료 신청. 관객 취소 버튼이 "취소/환불하기"가 된다 (#38)
  public boolean isRefundable() {
    return status == BookingStatus.PAID && amount > 0;
  }

  // 관객 취소 (#42). 처리 상태는 취소 전 상태로 정한다. 입장 여부는 서비스에서 확인한다
  public void cancel(LocalDateTime now) {
    this.cancelState = cancelStateOnCancel();
    this.status = BookingStatus.CANCELED;
    this.canceledAt = now;
  }

  // 입금 대기 → 입금 확인 필요, 입금 확인된 유료 → 환불 필요, 무료·현장 → 취소 완료(환불할 금액 없음)
  private BookingCancelState cancelStateOnCancel() {
    if (status == BookingStatus.PAYMENT_PENDING) {
      return BookingCancelState.PAYMENT_CHECK_NEEDED;
    }
    if (isRefundable()) {
      return BookingCancelState.REFUND_NEEDED;
    }
    return BookingCancelState.CANCEL_DONE;
  }

  // 입금 확인 (#41). 입금 대기인지는 서비스에서 확인한다. 누가 언제 처리했는지 남긴다
  public void confirmPayment(Long userId, LocalDateTime now) {
    this.status = BookingStatus.PAID;
    this.paidAt = now;
    this.paidBy = userId;
  }

  // 확인 취소 (#42): 잘못 처리한 입금 확인을 입금 대기로 되돌린다. 입금 처리 기록도 비운다
  public void revertPayment() {
    this.status = BookingStatus.PAYMENT_PENDING;
    this.paidAt = null;
    this.paidBy = null;
  }

  // 처리할 취소 건: 환불 필요, 입금 확인 필요 (#42)
  public boolean needsCancelProcessing() {
    return status == BookingStatus.CANCELED
        && cancelState != null
        && cancelState != BookingCancelState.CANCEL_DONE;
  }

  // 처리 상태를 취소 완료로 (#42). 되돌릴 수 없다. 누가 언제 했는지 남긴다
  public void completeCancel(Long userId, LocalDateTime now) {
    this.cancelState = BookingCancelState.CANCEL_DONE;
    this.cancelDoneAt = now;
    this.cancelDoneBy = userId;
  }

  // 입장 (#45, #46). 처음 1명이 들어올 때 입장 완료가 된다.
  // 현장 신청은 입장으로 입금을 확인하므로 이때 입금 처리 기록을 남긴다 (#41 비고)
  public void enter(Long userId, LocalDateTime now) {
    if (status == BookingStatus.ONSITE) {
      this.paidAt = now;
      this.paidBy = userId;
    }
    this.status = BookingStatus.ENTERED;
  }

  // 비밀번호 재설정 (#39). 이전 비밀번호로는 더 이상 조회할 수 없다
  public void changePassword(String passwordHash) {
    this.passwordHash = passwordHash;
  }

  public boolean isLookupLocked(LocalDateTime now) {
    return lookupLockedUntil != null && now.isBefore(lookupLockedUntil);
  }

  // 잠금이 끝난 뒤에 틀리면 처음부터 다시 센다. 이번 실패로 잠기면 true
  public boolean failLookup(LocalDateTime now) {
    if (lookupLockedUntil != null && !now.isBefore(lookupLockedUntil)) {
      lookupFailedCount = 0;
      lookupLockedUntil = null;
    }
    lookupFailedCount++;
    if (lookupFailedCount >= MAX_LOOKUP_FAILURES) {
      lookupLockedUntil = now.plus(LOOKUP_LOCK_DURATION);
      return true;
    }
    return false;
  }

  public void clearLookupFailures() {
    lookupFailedCount = 0;
    lookupLockedUntil = null;
  }
}
