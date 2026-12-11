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
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

// 개인정보를 파기하며 떼어 보관하는 거래 기록 (#56, 약관 제32조 ⑥·제37조).
// 관객을 알아볼 수 있는 값(이름·번호·입금자명·비밀번호)은 필드로 두지 않는다
@Getter
@Entity
@Table(name = "booking_records")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class BookingRecord extends BaseTimeEntity {

  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;

  @Enumerated(EnumType.STRING)
  @Column(name = "record_type", nullable = false, length = 20)
  private BookingRecordType recordType;

  @Column(name = "booking_id", nullable = false)
  private Long bookingId;

  @Column(name = "ticket_page_id", nullable = false)
  private Long ticketPageId;

  @Column(name = "concert_id", nullable = false)
  private Long concertId;

  @Column(name = "quantity", nullable = false)
  private int quantity;

  @Column(name = "amount", nullable = false)
  private int amount;

  @Enumerated(EnumType.STRING)
  @Column(name = "pay_type", nullable = false, length = 10)
  private BookingPayType payType;

  @Enumerated(EnumType.STRING)
  @Column(name = "status", nullable = false, length = 20)
  private BookingStatus status;

  @Column(name = "applied_at", nullable = false)
  private LocalDateTime appliedAt;

  @Column(name = "invited_band_id")
  private Long invitedBandId;

  @Column(name = "paid_at")
  private LocalDateTime paidAt;

  @Column(name = "paid_by")
  private Long paidBy;

  @Column(name = "issued_ticket_count")
  private Integer issuedTicketCount;

  @Column(name = "entered_count")
  private Integer enteredCount;

  @Column(name = "last_entered_at")
  private LocalDateTime lastEnteredAt;

  @Column(name = "canceled_at")
  private LocalDateTime canceledAt;

  @Enumerated(EnumType.STRING)
  @Column(name = "cancel_state", length = 30)
  private BookingCancelState cancelState;

  @Column(name = "cancel_done_at")
  private LocalDateTime cancelDoneAt;

  @Column(name = "cancel_done_by")
  private Long cancelDoneBy;

  @Column(name = "retain_until", nullable = false)
  private LocalDate retainUntil;

  private BookingRecord(BookingRecordType recordType, Booking booking, Long concertId) {
    this.recordType = recordType;
    this.bookingId = booking.getId();
    this.ticketPageId = booking.getTicketPageId();
    this.concertId = concertId;
    this.quantity = booking.getQuantity();
    this.amount = booking.getAmount();
    this.payType = booking.getPayType();
    this.status = booking.getStatus();
    // 신청할 때 개인정보 동의 시각을 신청 시각과 같은 값으로 저장한다
    this.appliedAt = booking.getPrivacyAgreedAt();
    this.canceledAt = booking.getCanceledAt();
  }

  // 신청 하나를 보관 행으로 바꾼다. 모두 계약·결제 기록 1행, 취소 처리 상태가 있으면 분쟁 기록 1행 더
  public static List<BookingRecord> archive(
      Booking booking, Long concertId, List<Ticket> tickets, LocalDate performDate) {
    List<BookingRecord> records = new ArrayList<>();
    records.add(contractPayment(booking, concertId, tickets, performDate));
    if (booking.getCancelState() != null) {
      records.add(dispute(booking, concertId, performDate));
    }
    return records;
  }

  private static BookingRecord contractPayment(
      Booking booking, Long concertId, List<Ticket> tickets, LocalDate performDate) {
    BookingRecord record =
        new BookingRecord(BookingRecordType.CONTRACT_PAYMENT, booking, concertId);
    record.invitedBandId = booking.getInvitedBandId();
    record.paidAt = booking.getPaidAt();
    record.paidBy = booking.getPaidBy();
    record.issuedTicketCount = tickets.size();
    record.enteredCount = (int) tickets.stream().filter(Ticket::isEntered).count();
    record.lastEnteredAt =
        tickets.stream()
            .map(Ticket::getEnteredAt)
            .filter(Objects::nonNull)
            .max(Comparator.naturalOrder())
            .orElse(null);
    record.retainUntil = BookingRecordType.CONTRACT_PAYMENT.retainUntil(performDate);
    return record;
  }

  private static BookingRecord dispute(Booking booking, Long concertId, LocalDate performDate) {
    BookingRecord record = new BookingRecord(BookingRecordType.DISPUTE, booking, concertId);
    record.cancelState = booking.getCancelState();
    record.cancelDoneAt = booking.getCancelDoneAt();
    record.cancelDoneBy = booking.getCancelDoneBy();
    record.retainUntil = BookingRecordType.DISPUTE.retainUntil(performDate);
    return record;
  }
}
