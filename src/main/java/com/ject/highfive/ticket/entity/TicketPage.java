package com.ject.highfive.ticket.entity;

import com.ject.highfive.global.common.entity.BaseTimeEntity;
import com.ject.highfive.global.crypto.AccountNumberConverter;
import jakarta.persistence.Column;
import jakarta.persistence.Convert;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.LocalDateTime;
import lombok.AccessLevel;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Getter
@Entity
@Table(name = "ticket_pages")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class TicketPage extends BaseTimeEntity {

  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;

  @Column(name = "concert_id", nullable = false)
  private Long concertId;

  @Column(name = "slug", nullable = false, length = 32)
  private String slug;

  @Enumerated(EnumType.STRING)
  @Column(name = "status", nullable = false, length = 20)
  private TicketPageStatus status;

  // null이면 무료 공연
  @Column(name = "price")
  private Integer price;

  @Column(name = "sales_limit", nullable = false)
  private int salesLimit;

  // 기본값은 공연 시작. 무료 공연도 신청 취소 마감으로 쓴다 (#32, #38)
  @Column(name = "cancel_deadline")
  private LocalDateTime cancelDeadline;

  @Column(name = "bank_name", nullable = false, length = 30)
  private String bankName;

  // AES-256-GCM 암호문으로 저장한다. 원문 길이 제한(30자)은 요청 검증에서 한다
  @Convert(converter = AccountNumberConverter.class)
  @Column(name = "account_number", nullable = false, length = 255)
  private String accountNumber;

  @Column(name = "account_holder", nullable = false, length = 30)
  private String accountHolder;

  @Column(name = "contact_phone", length = 20)
  private String contactPhone;

  @Column(name = "contact_link", length = 500)
  private String contactLink;

  @Column(name = "intro", length = 2000)
  private String intro;

  @Column(name = "notice", length = 2000)
  private String notice;

  // 생성 시점 공연 정보 JSON. 직렬화는 서비스가 맡는다 (#31)
  @Column(name = "concert_snapshot", nullable = false, columnDefinition = "text")
  private String concertSnapshot;

  @Column(name = "account_owner_user_id", nullable = false)
  private Long accountOwnerUserId;

  @Column(name = "created_by", nullable = false)
  private Long createdBy;

  // null이면 활성. 다시 만들기(#34)로 새 페이지가 생기면 채운다
  @Column(name = "deactivated_at")
  private LocalDateTime deactivatedAt;

  @Column(name = "personal_info_purged_at")
  private LocalDateTime personalInfoPurgedAt;

  @Builder
  private TicketPage(
      Long concertId,
      String slug,
      Integer price,
      int salesLimit,
      LocalDateTime cancelDeadline,
      String bankName,
      String accountNumber,
      String accountHolder,
      String contactPhone,
      String contactLink,
      String intro,
      String notice,
      String concertSnapshot,
      Long createdBy) {
    this.concertId = concertId;
    this.slug = slug;
    this.status = TicketPageStatus.SELLING;
    this.price = price;
    this.salesLimit = salesLimit;
    this.cancelDeadline = cancelDeadline;
    this.bankName = bankName;
    this.accountNumber = accountNumber;
    this.accountHolder = accountHolder;
    this.contactPhone = contactPhone;
    this.contactLink = contactLink;
    this.intro = intro;
    this.notice = notice;
    this.concertSnapshot = concertSnapshot;
    // 페이지는 주최 대표자만 만들므로 만든 사람이 기본 계좌 주인이다 (#44)
    this.accountOwnerUserId = createdBy;
    this.createdBy = createdBy;
  }

  // 공연 종료 후 Spotify 곡 정보를 뺀 스냅샷으로 바꾼다 (JECT-234, D19)
  public void replaceConcertSnapshot(String concertSnapshot) {
    this.concertSnapshot = concertSnapshot;
  }

  public boolean isFree() {
    return price == null;
  }

  public boolean isActive() {
    return deactivatedAt == null;
  }

  // 공연 시작이 지나면 DB 값과 상관없이 마감으로 본다 (#34). 스케줄러 없이 조회할 때 계산한다
  public TicketPageStatus currentStatus(LocalDateTime performStartAt, LocalDateTime now) {
    if (!now.isBefore(performStartAt)) {
      return TicketPageStatus.CLOSED;
    }
    return status;
  }

  public void pause() {
    this.status = TicketPageStatus.PAUSED;
  }

  public void resume() {
    this.status = TicketPageStatus.SELLING;
  }

  public void close() {
    this.status = TicketPageStatus.CLOSED;
  }

  // 다시 만들기(#34)로 새 페이지가 생기면 이전 링크로는 찾을 수 없다
  public void deactivate(LocalDateTime now) {
    this.deactivatedAt = now;
  }

  // 바꾸기 전에 처리한 입금 확인·입장 기록은 그대로 남는다 (#44)
  public void changeAccountOwner(Long userId) {
    this.accountOwnerUserId = userId;
  }

  private static final String PURGED = "(파기됨)";

  // 공연 종료 후 6개월이 지나면 사람을 알아볼 수 있는 값만 지운다 (#56, 약관 제32조).
  // 공연 정보와 거래 조건(표시·광고 기록)은 남겨 공연 화면이 그대로 열린다
  public void purgePersonalInfo(LocalDateTime now) {
    this.accountNumber = PURGED;
    this.accountHolder = PURGED;
    this.contactPhone = null;
    this.contactLink = null;
    this.personalInfoPurgedAt = now;
  }

  public boolean isPersonalInfoPurged() {
    return personalInfoPurgedAt != null;
  }
}
