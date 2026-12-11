package com.ject.highfive.ticket.notification;

import com.ject.highfive.booking.entity.BookingCancelState;
import com.ject.highfive.booking.event.BookingCanceledEvent;
import com.ject.highfive.concert.entity.Concert;
import com.ject.highfive.concert.repository.ConcertRepository;
import com.ject.highfive.notification.entity.NotificationTargetType;
import com.ject.highfive.notification.entity.NotificationType;
import com.ject.highfive.notification.service.NotificationCommand;
import com.ject.highfive.notification.service.NotificationDispatcher;
import com.ject.highfive.ticket.entity.TicketPage;
import com.ject.highfive.ticket.event.AccountOwnerChangedEvent;
import com.ject.highfive.ticket.repository.TicketPageRepository;
import com.ject.highfive.ticket.service.AccountOwnerReader;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

// 티켓 알림 (#42, #44). 받는 사람과 문구를 정해 공용 알림 발송기(NotificationDispatcher)에 넘긴다.
// 본 작업이 커밋된 뒤에만 보내고, 알림이 실패해도 본 작업(취소·계좌 주인 지정)에는 영향을 주지 않는다.
// 지금은 요청 스레드에서 바로 보낸다. 응답이 느려지면 @Async(NotificationAsyncConfig.EXECUTOR)를 붙인다
@Slf4j
@Component
@RequiredArgsConstructor
public class TicketNotificationListener {

  private static final String CANCELED_BODY = "티켓관리 탭의 취소 목록에서 확인해 주세요.";
  private static final String OWNER_ASSIGNED_BODY = "티켓관리 탭에서 온라인 입금 확인을 할 수 있어요.";

  private final TicketPageRepository ticketPageRepository;
  private final ConcertRepository concertRepository;
  private final AccountOwnerReader accountOwnerReader;
  private final NotificationDispatcher notificationDispatcher;

  @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
  public void onBookingCanceled(BookingCanceledEvent event) {
    try {
      bookingCanceled(event).ifPresent(notificationDispatcher::dispatch);
    } catch (RuntimeException e) {
      // 취소는 이미 저장됐다. 알림 실패로 관객에게 오류를 돌려주지 않는다
      log.error("티켓 취소 알림을 보내지 못했습니다. bookingId={}", event.bookingId(), e);
    }
  }

  // 환불할 것이 있거나 입금 여부를 확인해야 하면 환불 요청, 처리할 것이 없으면 취소 안내 (기획 기준)
  Optional<NotificationCommand> bookingCanceled(BookingCanceledEvent event) {
    Optional<TicketPage> page = ticketPageRepository.findById(event.ticketPageId());
    if (page.isEmpty()) {
      return Optional.empty();
    }
    Optional<Concert> concert =
        concertRepository.findWithoutLockByIdAndDeletedAtIsNull(page.get().getConcertId());
    if (concert.isEmpty()) {
      return Optional.empty();
    }
    List<Long> receivers = ticketManagers(page.get(), concert.get().getHostBandId());
    if (receivers.isEmpty()) {
      return Optional.empty();
    }
    boolean refund =
        event.cancelState() == BookingCancelState.REFUND_NEEDED
            || event.cancelState() == BookingCancelState.PAYMENT_CHECK_NEEDED;
    return Optional.of(
        new NotificationCommand(
            refund ? NotificationType.REFUND_REQUESTED : NotificationType.TICKET_CANCELED,
            receivers,
            concert.get().getTitle() + (refund ? " 환불 요청이 들어왔어요" : " 티켓 신청이 취소됐어요"),
            CANCELED_BODY,
            NotificationTargetType.TICKET_APPLICATION,
            event.bookingId()));
  }

  @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
  public void onAccountOwnerChanged(AccountOwnerChangedEvent event) {
    try {
      accountOwnerAssigned(event).ifPresent(notificationDispatcher::dispatch);
    } catch (RuntimeException e) {
      // 계좌 주인 지정은 이미 저장됐다. 알림 실패로 오류를 돌려주지 않는다
      log.error("계좌 주인 지정 알림을 보내지 못했습니다. concertId={}", event.concertId(), e);
    }
  }

  // 새 계좌 주인에게 "{공연명} 계좌 주인으로 지정됐어요". 주최 대표자가 자신을 고르면 보내지 않는다
  Optional<NotificationCommand> accountOwnerAssigned(AccountOwnerChangedEvent event) {
    if (event.newOwnerUserId().equals(event.changedByUserId())) {
      return Optional.empty();
    }
    return concertRepository
        .findWithoutLockByIdAndDeletedAtIsNull(event.concertId())
        .map(
            concert ->
                new NotificationCommand(
                    NotificationType.ACCOUNT_OWNER_ASSIGNED,
                    List.of(event.newOwnerUserId()),
                    concert.getTitle() + " 계좌 주인으로 지정됐어요",
                    OWNER_ASSIGNED_BODY,
                    NotificationTargetType.CONCERT,
                    concert.getId()));
  }

  // 주최 대표자와 지금 유효한 계좌 주인. 계좌 주인이 주최 대표자이면(기본값) 한 번만 보낸다
  private List<Long> ticketManagers(TicketPage page, Long hostBandId) {
    Set<Long> managers = new LinkedHashSet<>();
    managers.add(accountOwnerReader.hostLeaderUserId(hostBandId));
    managers.add(accountOwnerReader.resolveOwnerUserId(page, hostBandId));
    managers.remove(null);
    return List.copyOf(managers);
  }
}
