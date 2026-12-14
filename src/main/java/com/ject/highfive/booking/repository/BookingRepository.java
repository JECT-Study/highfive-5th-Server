package com.ject.highfive.booking.repository;

import com.ject.highfive.booking.entity.Booking;
import com.ject.highfive.booking.entity.BookingCancelState;
import com.ject.highfive.booking.entity.BookingStatus;
import jakarta.persistence.LockModeType;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface BookingRepository extends JpaRepository<Booking, Long> {

  // 같은 번호로 진행 중인 신청이 있는지 (취소한 신청은 빼서 다시 신청할 수 있다)
  boolean existsByTicketPageIdAndPhoneAndStatusNot(
      Long ticketPageId, String phone, BookingStatus status);

  // 취소되지 않은 신청이 하나라도 있는지 (공연 정보가 바뀌었을 때 신청자 안내 리마인드 알림)
  boolean existsByTicketPageIdAndStatusNot(Long ticketPageId, BookingStatus status);

  // 판매된 수량: 취소되지 않은 신청의 수량 합 (#35 남은 수량, #34 판매 카드)
  @Query(
      "select coalesce(sum(b.quantity), 0) from Booking b"
          + " where b.ticketPageId = :ticketPageId and b.status <> :canceled")
  long sumQuantityExcept(
      @Param("ticketPageId") Long ticketPageId, @Param("canceled") BookingStatus canceled);

  // 상태별 수량 합 (#34 판매 카드의 입금 확인 수)
  @Query(
      "select coalesce(sum(b.quantity), 0) from Booking b"
          + " where b.ticketPageId = :ticketPageId and b.status in :statuses")
  long sumQuantityByStatusIn(
      @Param("ticketPageId") Long ticketPageId,
      @Param("statuses") Collection<BookingStatus> statuses);

  // 내 티켓 조회(#38): 이 번호의 가장 최근 신청.
  // 진행 중인 신청은 번호당 1건뿐이고 그동안 새 신청이 생기지 않아, 있으면 늘 가장 최근 건이다
  Optional<Booking> findFirstByTicketPageIdAndPhoneOrderByIdDesc(Long ticketPageId, String phone);

  // 명단 (#40): 상태 필터와 입금자명 검색. 둘 다 null이면 전체. 최근 신청이 위
  @Query(
      "select b from Booking b where b.ticketPageId = :ticketPageId"
          + " and (:status is null or b.status = :status)"
          + " and (:keyword is null or b.depositorName like concat('%', :keyword, '%'))"
          + " order by b.id desc")
  List<Booking> search(
      @Param("ticketPageId") Long ticketPageId,
      @Param("status") BookingStatus status,
      @Param("keyword") String keyword);

  // 필터 칩의 상태별 건수 (#40)
  @Query(
      "select b.status as status, count(b) as count from Booking b"
          + " where b.ticketPageId = :ticketPageId group by b.status")
  List<StatusCount> countByStatus(@Param("ticketPageId") Long ticketPageId);

  interface StatusCount {
    BookingStatus getStatus();

    long getCount();
  }

  // 팀별 집계 (#43): 초대 밴드별 수량·금액 합. 선택 안함은 bandId가 null
  @Query(
      "select b.invitedBandId as bandId, sum(b.quantity) as quantity, sum(b.amount) as amount"
          + " from Booking b where b.ticketPageId = :ticketPageId and b.status in :statuses"
          + " group by b.invitedBandId")
  List<BandSum> sumByInvitedBand(
      @Param("ticketPageId") Long ticketPageId,
      @Param("statuses") Collection<BookingStatus> statuses);

  // 입금 확인 뒤 취소된 건 (#43 "취소 n매(금액)는 금액에서 빠져요"). 입금 대기에서 취소된 건은 받은 돈이 없어 뺀다
  @Query(
      "select b.invitedBandId as bandId, sum(b.quantity) as quantity, sum(b.amount) as amount"
          + " from Booking b where b.ticketPageId = :ticketPageId and b.status = :canceled"
          + " and b.paidAt is not null and b.amount > 0 group by b.invitedBandId")
  List<BandSum> sumPaidThenCanceledByInvitedBand(
      @Param("ticketPageId") Long ticketPageId, @Param("canceled") BookingStatus canceled);

  interface BandSum {
    Long getBandId();

    long getQuantity();

    long getAmount();
  }

  // 회원 탈퇴: 이 공연들 중 취소 처리가 남은(취소 상태가 주어진 값 중 하나인) 신청이 있는 공연 id.
  // 다시 만들기로 비활성화된 페이지의 신청은 관리 화면에서 처리할 수 없어, 넣으면 영영 탈퇴하지 못하므로 뺀다
  @Query(
      "select distinct p.concertId from Booking b, TicketPage p"
          + " where b.ticketPageId = p.id and p.concertId in :concertIds"
          + " and p.deactivatedAt is null"
          + " and b.cancelState in :cancelStates")
  List<Long> findConcertIdsWithCancelStateIn(
      @Param("concertIds") Collection<Long> concertIds,
      @Param("cancelStates") Collection<BookingCancelState> cancelStates);

  // 개인정보 파기 (#56): 한 페이지의 신청 전체. 취소 건도 포함한다
  List<Booking> findByTicketPageId(Long ticketPageId);

  // 비밀번호 실패 횟수를 셀 때. 동시에 틀린 요청이 와도 횟수가 빠지지 않게 행을 잠근다
  @Lock(LockModeType.PESSIMISTIC_WRITE)
  Optional<Booking> findForUpdateById(Long id);
}
