package com.ject.highfive.ticket.notification;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.willThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import com.ject.highfive.booking.entity.BookingCancelState;
import com.ject.highfive.booking.event.BookingCanceledEvent;
import com.ject.highfive.concert.repository.ConcertRepository;
import com.ject.highfive.notification.entity.NotificationTargetType;
import com.ject.highfive.notification.entity.NotificationType;
import com.ject.highfive.notification.service.NotificationCommand;
import com.ject.highfive.notification.service.NotificationDispatcher;
import com.ject.highfive.support.ConcertFixture;
import com.ject.highfive.support.TicketPageFixture;
import com.ject.highfive.ticket.entity.TicketPage;
import com.ject.highfive.ticket.event.AccountOwnerChangedEvent;
import com.ject.highfive.ticket.repository.TicketPageRepository;
import com.ject.highfive.ticket.service.AccountOwnerReader;
import java.util.Optional;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class TicketNotificationListenerTest {

  private static final Long PAGE_ID = 1L;
  private static final Long CONCERT_ID = 2L;
  private static final Long HOST_BAND_ID = 10L;
  private static final Long BOOKING_ID = 5L;
  private static final Long LEADER_ID = 100L;
  private static final Long OWNER_ID = 200L;

  @Mock TicketPageRepository ticketPageRepository;
  @Mock ConcertRepository concertRepository;
  @Mock AccountOwnerReader accountOwnerReader;
  @Mock NotificationDispatcher notificationDispatcher;
  @InjectMocks TicketNotificationListener listener;

  // 페이지와 공연을 찾고, 주최 대표자와 지금 유효한 계좌 주인을 정한다
  private void givenManagers(Long ownerId) {
    TicketPage page = TicketPageFixture.ticketPage(CONCERT_ID);
    given(ticketPageRepository.findById(PAGE_ID)).willReturn(Optional.of(page));
    given(concertRepository.findWithoutLockByIdAndDeletedAtIsNull(CONCERT_ID))
        .willReturn(Optional.of(ConcertFixture.concert(HOST_BAND_ID)));
    given(accountOwnerReader.hostLeaderUserId(HOST_BAND_ID)).willReturn(LEADER_ID);
    given(accountOwnerReader.resolveOwnerUserId(page, HOST_BAND_ID)).willReturn(ownerId);
  }

  private BookingCanceledEvent event(BookingCancelState state) {
    return new BookingCanceledEvent(BOOKING_ID, PAGE_ID, state);
  }

  @Test
  @DisplayName("입금 후 취소는 환불 요청 알림을 주최 대표자와 계좌 주인에게 보낸다")
  void refundRequestedToLeaderAndOwner() {
    givenManagers(OWNER_ID);

    NotificationCommand command =
        listener.bookingCanceled(event(BookingCancelState.REFUND_NEEDED)).orElseThrow();

    assertThat(command.type()).isEqualTo(NotificationType.REFUND_REQUESTED);
    assertThat(command.receiverUserIds()).containsExactly(LEADER_ID, OWNER_ID);
    assertThat(command.title()).endsWith("환불 요청이 들어왔어요");
    assertThat(command.targetType()).isEqualTo(NotificationTargetType.TICKET_APPLICATION);
    assertThat(command.targetId()).isEqualTo(BOOKING_ID);
  }

  @Test
  @DisplayName("계좌 주인이 주최 대표자이면 한 번만 보낸다")
  void onceWhenOwnerIsLeader() {
    givenManagers(LEADER_ID);

    NotificationCommand command =
        listener.bookingCanceled(event(BookingCancelState.PAYMENT_CHECK_NEEDED)).orElseThrow();

    assertThat(command.type()).isEqualTo(NotificationType.REFUND_REQUESTED);
    assertThat(command.receiverUserIds()).containsExactly(LEADER_ID);
  }

  @Test
  @DisplayName("처리할 것이 없는 취소(무료·현장)는 티켓 취소 알림이다")
  void cancelDoneIsTicketCanceled() {
    givenManagers(LEADER_ID);

    NotificationCommand command =
        listener.bookingCanceled(event(BookingCancelState.CANCEL_DONE)).orElseThrow();

    assertThat(command.type()).isEqualTo(NotificationType.TICKET_CANCELED);
    assertThat(command.title()).endsWith("티켓 신청이 취소됐어요");
  }

  @Test
  @DisplayName("공연이 삭제됐으면 알림을 보내지 않는다")
  void noNotificationForDeletedConcert() {
    given(ticketPageRepository.findById(PAGE_ID))
        .willReturn(Optional.of(TicketPageFixture.ticketPage(CONCERT_ID)));
    given(concertRepository.findWithoutLockByIdAndDeletedAtIsNull(CONCERT_ID))
        .willReturn(Optional.empty());

    listener.onBookingCanceled(event(BookingCancelState.REFUND_NEEDED));

    verify(notificationDispatcher, never()).dispatch(any());
  }

  @Test
  @DisplayName("알림 발송이 실패해도 예외를 밖으로 내보내지 않는다 (취소는 이미 저장됨)")
  void swallowsDispatchFailure() {
    givenManagers(OWNER_ID);
    willThrow(new RuntimeException("FCM 오류")).given(notificationDispatcher).dispatch(any());

    assertThatCode(() -> listener.onBookingCanceled(event(BookingCancelState.REFUND_NEEDED)))
        .doesNotThrowAnyException();
  }

  @Test
  @DisplayName("새 계좌 주인에게 계좌주인 지정 알림을 보내고, 누르면 공연으로 간다")
  void accountOwnerAssigned() {
    given(concertRepository.findWithoutLockByIdAndDeletedAtIsNull(CONCERT_ID))
        .willReturn(Optional.of(ConcertFixture.concert(HOST_BAND_ID)));

    NotificationCommand command =
        listener
            .accountOwnerAssigned(new AccountOwnerChangedEvent(CONCERT_ID, OWNER_ID, LEADER_ID))
            .orElseThrow();

    assertThat(command.type()).isEqualTo(NotificationType.ACCOUNT_OWNER_ASSIGNED);
    assertThat(command.receiverUserIds()).containsExactly(OWNER_ID);
    assertThat(command.title()).endsWith("계좌 주인으로 지정됐어요");
    assertThat(command.targetType()).isEqualTo(NotificationTargetType.CONCERT);
  }

  @Test
  @DisplayName("주최 대표자가 자신을 계좌 주인으로 고르면 알림을 보내지 않는다")
  void noNotificationWhenLeaderAssignsSelf() {
    listener.onAccountOwnerChanged(new AccountOwnerChangedEvent(CONCERT_ID, LEADER_ID, LEADER_ID));

    verify(notificationDispatcher, never()).dispatch(any());
  }

  @Test
  @DisplayName("계좌 주인 지정 알림이 실패해도 예외를 밖으로 내보내지 않는다")
  void swallowsOwnerNotificationFailure() {
    given(concertRepository.findWithoutLockByIdAndDeletedAtIsNull(CONCERT_ID))
        .willReturn(Optional.of(ConcertFixture.concert(HOST_BAND_ID)));
    willThrow(new RuntimeException("FCM 오류")).given(notificationDispatcher).dispatch(any());

    assertThatCode(
            () ->
                listener.onAccountOwnerChanged(
                    new AccountOwnerChangedEvent(CONCERT_ID, OWNER_ID, LEADER_ID)))
        .doesNotThrowAnyException();
  }
}
